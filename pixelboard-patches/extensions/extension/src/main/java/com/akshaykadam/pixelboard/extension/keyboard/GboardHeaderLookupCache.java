/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.keyboard;

import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Resource-ID view lookup cache for {@link GboardExpressiveLookRuntime}.
 *
 * <p>{@code GboardExpressiveLookRuntime.Targets.onPreDraw()} runs on every frame (60-120fps) and
 * repeatedly looks up views by resource entry name (toolbar menu/mic keys, IME action key,
 * candidate holders). Resolving each entry name once per process via
 * {@link Resources#getIdentifier(String, String, String)} eliminates per-frame
 * {@link Resources#getResourceEntryName(int)} JNI calls and temporary {@code String} allocations
 * while preserving exact visibility filtering and reverse-child traversal semantics.</p>
 */
final class GboardHeaderLookupCache {
    /** Maps resource entry name -> resolved positive R.id integer. */
    private static final ConcurrentHashMap<String, Integer> resolvedIds =
            new ConcurrentHashMap<String, Integer>();

    private GboardHeaderLookupCache() {
    }

    /** Returns {@code true} when {@code id} is a non-framework, non-NO_ID Android resource ID. */
    static boolean isAppResourceId(int id) {
        return id != View.NO_ID && (id >>> 24) > 0x01;
    }

    static int getCachedId(String idName) {
        if (idName == null) {
            return 0;
        }
        Integer cached = resolvedIds.get(idName);
        return cached != null ? cached.intValue() : 0;
    }

    static void cacheResolvedId(String idName, int id) {
        if (idName != null && isAppResourceId(id)) {
            resolvedIds.put(idName, Integer.valueOf(id));
        }
    }

    static void clearCacheForTests() {
        resolvedIds.clear();
    }

    /**
     * Resolves {@code idName} to an Android resource ID once and caches it.
     * Returns {@code 0} only if {@code getIdentifier} could not resolve it.
     */
    private static int resolveId(View view, String idName) {
        int cached = getCachedId(idName);
        if (cached != 0) {
            return cached;
        }
        try {
            Resources resources = view.getResources();
            if (resources == null) {
                return 0;
            }
            Context context = view.getContext();
            int id = 0;
            if (context != null) {
                String pkg = context.getPackageName();
                if (pkg != null && !pkg.isEmpty()) {
                    id = resources.getIdentifier(idName, "id", pkg);
                }
            }
            if (id == 0) {
                int viewId = view.getId();
                if (isAppResourceId(viewId)) {
                    String resPkg = resources.getResourcePackageName(viewId);
                    if (resPkg != null && !resPkg.isEmpty()) {
                        id = resources.getIdentifier(idName, "id", resPkg);
                    }
                }
            }
            if (isAppResourceId(id)) {
                resolvedIds.put(idName, Integer.valueOf(id));
                return id;
            }
            return 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /**
     * Fast cached drop-in replacement for {@code GboardExpressiveLookRuntime.findViewByIdName}.
     */
    static View findViewByIdName(View root, String idName) {
        if (root == null || idName == null) {
            return null;
        }
        int resId = resolveId(root, idName);
        if (resId != 0) {
            return findViewById(root, resId, false);
        }
        View found = findViewByIdNameLegacy(root, idName);
        if (found != null) {
            cacheResolvedId(idName, found.getId());
        }
        return found;
    }

    /**
     * Fast cached drop-in replacement for {@code GboardExpressiveLookRuntime.findShownViewByIdName}.
     * Preserves exact visibility filtering and reverse-child traversal semantics with zero JNI
     * calls and zero allocations after initial ID resolution.
     */
    static View findShownViewByIdName(View root, String idName) {
        if (root == null || idName == null || root.getVisibility() != View.VISIBLE) {
            return null;
        }
        int resId = resolveId(root, idName);
        if (resId != 0) {
            return findViewById(root, resId, true);
        }
        View found = findShownViewByIdNameLegacy(root, idName);
        if (found != null) {
            cacheResolvedId(idName, found.getId());
        }
        return found;
    }

    private static View findViewById(View view, int targetId, boolean shownOnly) {
        if (shownOnly && view.getVisibility() != View.VISIBLE) {
            return null;
        }
        if (view.getId() == targetId) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View found = findViewById(group.getChildAt(i), targetId, shownOnly);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static View findShownViewByIdNameLegacy(View view, String idName) {
        if (view.getVisibility() != View.VISIBLE) {
            return null;
        }
        int id = view.getId();
        if (isAppResourceId(id)) {
            try {
                if (idName.equals(view.getResources().getResourceEntryName(id))) {
                    return view;
                }
            } catch (Resources.NotFoundException ignored) {
                // Generated ids have no entry name.
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View found = findShownViewByIdNameLegacy(group.getChildAt(i), idName);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static View findViewByIdNameLegacy(View view, String idName) {
        int id = view.getId();
        if (isAppResourceId(id)) {
            try {
                if (idName.equals(view.getResources().getResourceEntryName(id))) {
                    return view;
                }
            } catch (Resources.NotFoundException ignored) {
                // Generated ids have no entry name.
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findViewByIdNameLegacy(group.getChildAt(i), idName);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
