#!/usr/bin/env python3
"""
PixelBoard APK Resource Sanitizer
Restores pristine binary XML resources from the input APK whenever Morphe's
ResourceIdProcessor or ARSCLib corrupts attributes (e.g. expanding '?' to '?attr/'
or adding backslashes like '\\?123').
Then re-aligns with zipalign and signs with apksigner using the PixelBoard keystore.
"""

import sys
import os
import glob
import shutil
import tempfile
import zipfile
import subprocess

def find_sdk_tool(tool_name):
    # Check environment variables
    for env_var in ['ANDROID_HOME', 'ANDROID_SDK_ROOT']:
        val = os.environ.get(env_var)
        if val:
            candidates = sorted(glob.glob(os.path.join(val, 'build-tools', '*', tool_name)), reverse=True)
            if candidates:
                return candidates[0]

    # Check default macOS path
    default_path = os.path.expanduser('~/Library/Android/sdk/build-tools')
    candidates = sorted(glob.glob(os.path.join(default_path, '*', tool_name)), reverse=True)
    if candidates:
        return candidates[0]

    # Check which
    which_path = shutil.which(tool_name)
    if which_path:
        return which_path

    return None

PRESERVED_XML_PATTERNS = {
    'AndroidManifest.xml',
    'res/xml/settings.xml',
    'res/xml/settings_legacy.xml',
    'res/xml/spell_checker.xml',
    'res/xml/setting_expression.xml',
    'res/xml/setting_clipboard.xml',
    'res/xml/setting_preferences.xml',
    'res/drawable/drawable_0x7f080516.xml',
    'res/drawable/drawable_0x7f08054d.xml',
    # Known obfuscated paths for Gboard 18.6.3
    'res/B_o.xml',
    'res/IeH.xml',
    'res/oXv.xml',
    'res/41N.xml',
    'res/Zn9.xml',
    'res/70O.xml',
    'res/cWf.xml',
}

PIXELBOARD_MARKERS = [
    b'pixelboard',
    b'gboardpatches',
    b'gboard_patches',
    b'akshaykadam',
    b'GboardPatchesSettingsActivity',
    b'PixelBoardUpdateActivity',
]

def resolve_target_resource_paths(input_apk, aapt2_path):
    if not aapt2_path or not os.path.isfile(aapt2_path):
        return set()
    try:
        res = subprocess.run([aapt2_path, 'dump', 'resources', input_apk], capture_output=True, text=True, timeout=10)
        if res.returncode != 0:
            return set()
        patterns = [
            r'xml/settings\b',
            r'xml/settings_legacy\b',
            r'xml/settings_homepage\b',
            r'xml/settings_legacy_homepage\b',
            r'xml/spell_checker\b',
            r'xml/setting_expression\b',
            r'xml/setting_clipboard\b',
            r'xml/setting_preferences\b',
            r'0x7f080516',
            r'0x7f08054d',
        ]
        import re
        resolved = set()
        current_match = False
        for line in res.stdout.splitlines():
            if line.strip().startswith('resource '):
                current_match = any(re.search(p, line) for p in patterns)
            if current_match:
                m = re.search(r'\(file\)\s+(\S+\.xml)', line)
                if m:
                    resolved.add(m.group(1))
        return resolved
    except Exception as e:
        print(f"⚠️ Warning: Could not resolve dynamic resource paths: {e}")
        return set()

def sanitize_apk(target_apk, input_apk, keystore_path):
    if not os.path.isfile(target_apk):
        print(f"Target APK does not exist: {target_apk}")
        sys.exit(1)
    if not os.path.isfile(input_apk):
        print(f"Input APK does not exist: {input_apk}")
        sys.exit(1)

    zipalign = find_sdk_tool('zipalign')
    apksigner = find_sdk_tool('apksigner')
    if not zipalign or not apksigner:
        raise SystemExit("Android SDK build-tools with zipalign and apksigner are required.")

    aapt2 = find_sdk_tool('aapt2')
    dynamic_paths = resolve_target_resource_paths(input_apk, aapt2)
    all_preserved_patterns = PRESERVED_XML_PATTERNS | dynamic_paths

    print(f"🔍 Checking {target_apk} against {input_apk} for stock XML restoration and uncompressed native libraries...")
    entries_to_restore = {}
    compressed_native_libs = []
    with zipfile.ZipFile(input_apk, 'r') as zin, zipfile.ZipFile(target_apk, 'r') as zout:
        in_names = set(zin.namelist())
        for info in zout.infolist():
            name = info.filename
            if is_native_lib_entry(name) and info.compress_type != zipfile.ZIP_STORED:
                compressed_native_libs.append(name)
            if name.endswith('.xml'):
                # Always preserve newly added PixelBoard XML resources
                if name not in in_names:
                    continue

                out_data = zout.read(name)

                # Always preserve intentionally modified PixelBoard XML resources
                if name in all_preserved_patterns:
                    continue

                out_lower = out_data.lower()
                if any(m.lower() in out_lower for m in PIXELBOARD_MARKERS):
                    continue

                in_data = zin.read(name)
                # If Morphe's ARSCLib re-encoded or altered the pristine binary XML, restore it
                if out_data != in_data:
                    entries_to_restore[name] = in_data

    with tempfile.TemporaryDirectory(prefix='.pixelboard-apk-', dir=os.path.dirname(os.path.abspath(target_apk))) as workdir:
        source_apk = target_apk
        if entries_to_restore or compressed_native_libs:
            if entries_to_restore:
                print(f"🔧 Restoring {len(entries_to_restore)} pristine stock XML resource(s) from input APK...")
            if compressed_native_libs:
                print(f"🔧 Re-storing {len(compressed_native_libs)} native library entry(ies) uncompressed...")
            source_apk = os.path.join(workdir, 'restored.apk')
            with zipfile.ZipFile(target_apk, 'r') as original, zipfile.ZipFile(source_apk, 'w') as restored:
                for entry in original.infolist():
                    if is_native_lib_entry(entry.filename):
                        clean_info = zipfile.ZipInfo(entry.filename, date_time=entry.date_time)
                        clean_info.compress_type = zipfile.ZIP_STORED
                        clean_info.external_attr = entry.external_attr
                        restored.writestr(clean_info, original.read(entry), compress_type=zipfile.ZIP_STORED)
                    else:
                        data = entries_to_restore.get(entry.filename)
                        restored.writestr(entry, original.read(entry) if data is None else data)

        aligned_apk = os.path.join(workdir, 'aligned.apk')
        signed_apk = os.path.join(workdir, 'signed.apk')
        run_apk_tool([zipalign, '-P', '16', '-f', '4', source_apk, aligned_apk], 'APK alignment')
        ks_alias = os.environ.get('PIXELBOARD_KEYSTORE_ALIAS', 'pixelboard')
        ks_pass_arg = (
            'env:PIXELBOARD_KEYSTORE_PASSWORD'
            if 'PIXELBOARD_KEYSTORE_PASSWORD' in os.environ
            else 'pass:pixelboard'
        )
        key_pass_arg = (
            'env:PIXELBOARD_KEY_PASSWORD'
            if 'PIXELBOARD_KEY_PASSWORD' in os.environ
            else ks_pass_arg
        )
        lineage_path = os.environ.get('PIXELBOARD_LINEAGE_PATH', '')
        legacy_ks_path = os.environ.get('PIXELBOARD_LEGACY_KEYSTORE_PATH', '')
        if lineage_path and legacy_ks_path and os.path.isfile(lineage_path) and os.path.isfile(legacy_ks_path):
            legacy_alias = os.environ.get('PIXELBOARD_LEGACY_KEYSTORE_ALIAS', 'pixelboard')
            legacy_ks_pass = (
                'env:PIXELBOARD_LEGACY_KEYSTORE_PASSWORD'
                if 'PIXELBOARD_LEGACY_KEYSTORE_PASSWORD' in os.environ
                else 'pass:pixelboard'
            )
            legacy_key_pass = (
                'env:PIXELBOARD_LEGACY_KEY_PASSWORD'
                if 'PIXELBOARD_LEGACY_KEY_PASSWORD' in os.environ
                else legacy_ks_pass
            )
            rotation_min_sdk = os.environ.get('PIXELBOARD_ROTATION_MIN_SDK', '28')
            sign_cmd = [
                apksigner, 'sign',
                '--ks', legacy_ks_path,
                '--ks-pass', legacy_ks_pass,
                '--key-pass', legacy_key_pass,
                '--ks-key-alias', legacy_alias,
                '--next-signer',
                '--ks', keystore_path,
                '--ks-pass', ks_pass_arg,
                '--key-pass', key_pass_arg,
                '--ks-key-alias', ks_alias,
                '--lineage', lineage_path,
                '--rotation-min-sdk-version', rotation_min_sdk,
                '--v2-signing-enabled', 'true',
                '--v3-signing-enabled', 'true',
                '--out', signed_apk,
                aligned_apk,
            ]
        else:
            sign_cmd = [
                apksigner, 'sign',
                '--ks', keystore_path,
                '--ks-pass', ks_pass_arg,
                '--key-pass', key_pass_arg,
                '--ks-key-alias', ks_alias,
                '--v2-signing-enabled', 'true',
                '--v3-signing-enabled', 'true',
                '--out', signed_apk,
                aligned_apk,
            ]
        run_apk_tool(sign_cmd, 'APK signing')
        run_apk_tool([zipalign, '-c', '-P', '16', '4', signed_apk], 'APK alignment verification')
        # API 24 is the first release that can verify a v2 signature.
        run_apk_tool([apksigner, 'verify', '--min-sdk-version', '24', signed_apk], 'APK signature verification')
        os.replace(signed_apk, target_apk)
    print("✅ Signed APK passed signature and alignment verification.")


def is_native_lib_entry(filename):
    return filename.startswith('lib/') and filename.endswith('.so')


def run_apk_tool(command, description):
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        details = (result.stderr or result.stdout).strip()
        raise SystemExit(f"{description} failed: {details}")

if __name__ == '__main__':
    if len(sys.argv) < 4:
        print("Usage: python3 sanitize_apk_resources.py <target_apk> <input_apk> <keystore_path>")
        sys.exit(1)
    sanitize_apk(sys.argv[1], sys.argv[2], sys.argv[3])
