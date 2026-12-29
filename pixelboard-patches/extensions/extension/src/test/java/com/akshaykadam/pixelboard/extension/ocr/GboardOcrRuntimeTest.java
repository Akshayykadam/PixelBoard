package com.akshaykadam.pixelboard.extension.ocr;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Parcel;
import android.os.Parcelable;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodSubtype;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.RelativeLayout;
import android.widget.TextView;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.Executor;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardOcrRuntimeTest {

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        GboardOcrSettings.preferences(context).edit().clear().commit();
        GboardOcrRuntime.resetForTesting();
        GboardOcrUiRuntime.resetForTesting();
        GboardOcrModelManager.resetForTesting();
        GboardOcrRuntime.registerOcrTypes(
                GboardOcrBridgeTest.FakeTaskImpl.class,
                GboardOcrBridgeTest.FakeText.class,
                GboardOcrBridgeTest.FakeTextBlock.class,
                GboardOcrBridgeTest.FakeLine.class,
                GboardOcrBridgeTest.FakeElement.class);
    }

    @After
    public void tearDown() {
        GboardOcrUiRuntime.resetForTesting();
        GboardOcrRuntime.resetForTesting();
        GboardOcrModelManager.resetForTesting();
    }

    public static final class FakeLanguageTag {
        public final String n;

        public FakeLanguageTag(String tag) {
            this.n = tag;
        }
    }

    public static final class FakeImeDef {
        public final FakeLanguageTag f;

        public FakeImeDef(String tag) {
            this.f = new FakeLanguageTag(tag);
        }
    }

    public static final class FakeImeDefWithFieldA {
        public final Object A;

        public FakeImeDefWithFieldA(String tag) {
            this.A = new FakeLanguageTag(tag);
        }
    }

    public static final class FakeInputImage {
        private final Bitmap bitmap;

        public FakeInputImage(Bitmap bitmap) {
            this.bitmap = bitmap;
        }
    }

    public static final class FakeInputImageMethodOnly {
        private final Object wrapped;

        public FakeInputImageMethodOnly(Bitmap bitmap) {
            this.wrapped = bitmap;
        }

        public Bitmap getBitmap() {
            return (Bitmap) wrapped;
        }
    }

    public static final class CustomLanguageTag {
        private final String raw;

        public CustomLanguageTag(String raw) {
            this.raw = raw;
        }

        @Override
        public String toString() {
            return raw;
        }
    }

    public static final class FakeImeDefWithTypedField {
        public final CustomLanguageTag z;

        public FakeImeDefWithTypedField(String tag) {
            this.z = new CustomLanguageTag(tag);
        }
    }

    public interface FakeTextRecognizer {
        GboardOcrBridgeTest.FakeTaskImpl b(FakeInputImage image);

        void close();
    }

    public static final class FakeStockRecognizer implements FakeTextRecognizer {
        public boolean closed;
        public int callCount;
        public GboardOcrBridgeTest.FakeTaskImpl nextTask;

        @Override
        public GboardOcrBridgeTest.FakeTaskImpl b(FakeInputImage image) {
            callCount++;
            return nextTask;
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    public static final class FakeOptional<T> {
        private final T value;

        private FakeOptional(T value) {
            this.value = value;
        }

        public static <T> FakeOptional<T> of(T value) {
            return new FakeOptional<T>(value);
        }

        public static <T> FakeOptional<T> empty() {
            return new FakeOptional<T>(null);
        }

        public boolean isPresent() {
            return value != null;
        }

        public T get() {
            if (value == null) {
                throw new IllegalStateException("Empty FakeOptional");
            }
            return value;
        }
    }

    public static final class FakeOnSuccessListener {
        public int callCount;
        public Object lastResult;

        public void e(Object result) {
            callCount++;
            lastResult = result;
        }
    }

    public static final class FakeNamedSuccessListener {
        public int onSuccessCount;
        public int otherCount;

        public void z(Object ignored) {
            otherCount++;
        }

        public void onSuccess(Object result) {
            onSuccessCount++;
        }
    }

    public static final class PreviewView extends FrameLayout {
        public PreviewView(Context context) {
            super(context);
        }
    }

    public static final class FakeCapturePeer {
        public final Context context;
        public final FrameLayout parentContainer;
        public final PreviewView previewView;

        public FakeCapturePeer(Context context) {
            this.context = context;
            this.parentContainer = new FrameLayout(context);
            this.previewView = new PreviewView(context);
            this.parentContainer.addView(this.previewView);
        }
    }

    public static final class FakePeerWithRelativeLayout {
        public final Context context;
        public final RelativeLayout rootContainer;
        public final PreviewView previewView;
        public final LinearLayout insertPanel;

        public FakePeerWithRelativeLayout(Context context) {
            this.context = context;
            this.rootContainer = new RelativeLayout(context);
            this.previewView = new PreviewView(context);
            this.rootContainer.addView(this.previewView);
            this.insertPanel = new LinearLayout(context);
            this.insertPanel.setTag(".ocr_insert_panel");
            this.insertPanel.setVisibility(View.GONE);
            this.rootContainer.addView(this.insertPanel, new RelativeLayout.LayoutParams(
                    RelativeLayout.LayoutParams.MATCH_PARENT, 180));
        }
    }

    public static final class FakePeerWithLinearParent {
        public final Context context;
        public final android.widget.LinearLayout linearParent;
        public final PreviewView previewView;

        public FakePeerWithLinearParent(Context context) {
            this.context = context;
            this.linearParent = new android.widget.LinearLayout(context);
            this.previewView = new PreviewView(context);
            this.linearParent.addView(this.previewView);
        }
    }

    public static final class FakePeerFallbackContainerOnly {
        public final Context context;
        public final FrameLayout container;

        public FakePeerFallbackContainerOnly(Context context) {
            this.context = context;
            this.container = new FrameLayout(context);
        }
    }

    public static final class FakeVoidTask {
        public Object result;
        public boolean tryResultCalled;
        public GboardOcrBridgeTest.FakeOnSuccessCallback attachedListener;

        public boolean d(Object value) {
            tryResultCalled = true;
            return true;
        }

        public void n(GboardOcrBridgeTest.FakeOnSuccessCallback listener) {
            this.attachedListener = listener;
            if (result != null && listener != null) {
                listener.e(result);
            }
        }
    }

    public interface FakeVoidTaskRecognizer {
        FakeVoidTask b(FakeInputImage image);

        void close();
    }

    public static final class FakeVoidTaskStockRecognizer implements FakeVoidTaskRecognizer {
        public FakeVoidTask nextVoidTask;
        public Object lastInputImage;

        @Override
        public FakeVoidTask b(FakeInputImage image) {
            lastInputImage = image;
            return nextVoidTask;
        }

        @Override
        public void close() {
        }
    }

    public static final class FakeCapturePeerWithInnerListener {
        public final Context context;
        public int callbackCount;
        public Object lastResult;

        public FakeCapturePeerWithInnerListener(Context context) {
            this.context = context;
        }

        public GboardOcrBridgeTest.FakeOnSuccessCallback createInnerListener() {
            return new InnerListener();
        }

        public final class InnerListener implements GboardOcrBridgeTest.FakeOnSuccessCallback {
            @Override
            public void e(Object result) {
                callbackCount++;
                lastResult = result;
            }
        }
    }

    public static final class CallbackSuccessListener implements GboardOcrBridgeTest.FakeOnSuccessCallback {
        public int callCount;
        public Object lastResult;

        @Override
        public void e(Object result) {
            callCount++;
            lastResult = result;
        }
    }

    public static final class UnrelatedFieldHolder {
        public final String n;

        public UnrelatedFieldHolder(String value) {
            this.n = value;
        }
    }

    public static class BaseImeDefWithLanguageTag {
        public final FakeLanguageTag baseTag;

        public BaseImeDefWithLanguageTag(String tag) {
            this.baseTag = new FakeLanguageTag(tag);
        }
    }

    public static final class SubImeDefWithMisleadingFieldF extends BaseImeDefWithLanguageTag {
        public final UnrelatedFieldHolder f;

        public SubImeDefWithMisleadingFieldF(String misleadingTag, String genuineTag) {
            super(genuineTag);
            this.f = new UnrelatedFieldHolder(misleadingTag);
        }
    }

    public static final class ImeDefWithOnlyMisleadingFieldF {
        public final UnrelatedFieldHolder f = new UnrelatedFieldHolder("en-US");
        public final UnrelatedFieldHolder A = new UnrelatedFieldHolder("en-US");
    }

    public static final class ImeDefWithObjectFieldFAndDeclaredLanguageTag {
        public final Object f;
        public final FakeLanguageTag z;

        public ImeDefWithObjectFieldFAndDeclaredLanguageTag(String fTag, String zTag) {
            this.f = new FakeLanguageTag(fTag);
            this.z = new FakeLanguageTag(zTag);
        }
    }

    public static final class ImeDefWithLocaleAndMisleadingF {
        public final UnrelatedFieldHolder f = new UnrelatedFieldHolder("en-US");
        public final Locale locale;

        public ImeDefWithLocaleAndMisleadingF(Locale locale) {
            this.locale = locale;
        }
    }

    public static final class FakeObfuscatedTag implements Parcelable {
        @SuppressWarnings("unused")
        private volatile Locale s;
        public final String n;

        public FakeObfuscatedTag(String n, Locale s) {
            this.n = n;
            this.s = s;
        }

        @Override
        public String toString() {
            return n;
        }

        @Override
        public int describeContents() {
            return 0;
        }

        @Override
        public void writeToParcel(Parcel dest, int flags) {
        }

        public static final Creator<FakeObfuscatedTag> CREATOR =
                new Creator<FakeObfuscatedTag>() {
                    @Override
                    public FakeObfuscatedTag createFromParcel(Parcel in) {
                        return new FakeObfuscatedTag("", null);
                    }

                    @Override
                    public FakeObfuscatedTag[] newArray(int size) {
                        return new FakeObfuscatedTag[size];
                    }
                };
    }

    public static final class FakeObfuscatedImeDef {
        public final Object f;
        public final String e;

        public FakeObfuscatedImeDef(Object f, String e) {
            this.f = f;
            this.e = e;
        }
    }

    public static final class FakeLiveEntry {
        private final FakeObfuscatedImeDef imeDef;
        private final InputMethodSubtype subtype;

        public FakeLiveEntry(FakeObfuscatedImeDef imeDef, InputMethodSubtype subtype) {
            this.imeDef = imeDef;
            this.subtype = subtype;
        }

        public FakeObfuscatedImeDef g() {
            return imeDef;
        }

        public InputMethodSubtype f() {
            return subtype;
        }
    }

    public static final class FakeLiveDelegate {
        private final FakeLiveEntry entry;

        public FakeLiveDelegate(FakeLiveEntry entry) {
            this.entry = entry;
        }

        public FakeLiveEntry y() {
            return entry;
        }
    }

    public static final class FakePeerWithLiveKeyboard {
        public final Context context;
        public final FrameLayout parentContainer;
        public final PreviewView previewView;
        public final FakeLiveDelegate e;

        public FakePeerWithLiveKeyboard(Context context, FakeLiveDelegate delegate) {
            this.context = context;
            this.parentContainer = new FrameLayout(context);
            this.previewView = new PreviewView(context);
            this.parentContainer.addView(this.previewView);
            this.e = delegate;
        }
    }

    @Test
    public void onOcrExtensionOpenExtractsRussianLanguageTagAndResolvesCyrillic() {
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDef("ru-RU"));

        Assert.assertEquals("ru-RU", GboardOcrRuntime.resolveActiveLanguageTag());
        Assert.assertEquals(
                OcrScript.CYRILLIC,
                OcrScript.resolveFromLanguageTag(GboardOcrRuntime.resolveActiveLanguageTag()));
        Assert.assertEquals(OcrScript.CYRILLIC, GboardOcrRuntime.resolveEffectiveScript(context));

        GboardOcrSettings.writeOfflineScript(context, OcrScript.CJK);
        Assert.assertEquals(OcrScript.CJK, GboardOcrRuntime.resolveEffectiveScript(context));

        GboardOcrSettings.writeOfflineScript(context, OcrScript.AUTO);
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDefWithFieldA("uk-UA"));
        Assert.assertEquals("uk-UA", GboardOcrRuntime.resolveActiveLanguageTag());
        Assert.assertEquals(OcrScript.CYRILLIC, GboardOcrRuntime.resolveEffectiveScript(context));

        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDefWithTypedField("ja-JP"));
        Assert.assertEquals("ja-JP", GboardOcrRuntime.resolveActiveLanguageTag());
        Assert.assertEquals(OcrScript.CJK, GboardOcrRuntime.resolveEffectiveScript(context));
    }

    @Test
    public void extractLanguageTagPrefersTypedFieldsOverObfuscatedNamesAndIgnoresUntypedN() {
        Assert.assertEquals(
                "ru-RU",
                GboardOcrRuntime.extractLanguageTagFromImeDef(
                        new SubImeDefWithMisleadingFieldF("en-US", "ru-RU")));
        Assert.assertEquals(
                "ru-RU",
                GboardOcrRuntime.extractLanguageTagFromImeDef(
                        new ImeDefWithObjectFieldFAndDeclaredLanguageTag("en-US", "ru-RU")));
        Assert.assertNull(
                GboardOcrRuntime.extractLanguageTagFromImeDef(
                        new ImeDefWithOnlyMisleadingFieldF()));
        Assert.assertEquals(
                "ru-RU",
                GboardOcrRuntime.extractLanguageTagFromImeDef(
                        new ImeDefWithLocaleAndMisleadingF(new Locale("ru", "RU"))));

        // Obfuscated Gboard 18.8.3 LanguageTag (Parcelable + Locale field + String n, null Locale).
        FakeObfuscatedImeDef obfuscatedRussian = new FakeObfuscatedImeDef(
                new FakeObfuscatedTag("ru-RU", null),
                "ru");
        Assert.assertEquals(
                "ru-RU",
                GboardOcrRuntime.extractLanguageTagFromImeDef(obfuscatedRussian));

        // Placeholder tags ("und", "zz") fall back to ImeDef.e language when valid.
        FakeObfuscatedImeDef placeholderWithFallbackE = new FakeObfuscatedImeDef(
                new FakeObfuscatedTag("und", Locale.ROOT),
                "uk-UA");
        Assert.assertEquals(
                "uk-UA",
                GboardOcrRuntime.extractLanguageTagFromImeDef(placeholderWithFallbackE));

        Assert.assertFalse(GboardOcrRuntime.isPlausibleLanguageTag("und"));
        Assert.assertFalse(GboardOcrRuntime.isPlausibleLanguageTag("zz"));
        Assert.assertTrue(GboardOcrRuntime.isPlausibleLanguageTag("ru-RU"));
    }

    @Test
    public void refreshActiveLanguageTagFromPeerDetectsLiveKeyboardAndExpandsUiSwitcher() {
        // Extension opens with placeholder tag; live peer delegate supplies Russian ImeDef.
        GboardOcrRuntime.onOcrExtensionOpen(
                context,
                new FakeObfuscatedImeDef(new FakeObfuscatedTag("und", null), "zz"));
        Assert.assertNull(GboardOcrRuntime.resolveActiveLanguageTag());

        InputMethodSubtype subtype = new InputMethodSubtype.InputMethodSubtypeBuilder()
                .setSubtypeLocale("en_US")
                .build();
        FakePeerWithLiveKeyboard peer = new FakePeerWithLiveKeyboard(
                context,
                new FakeLiveDelegate(
                        new FakeLiveEntry(
                                new FakeObfuscatedImeDef(
                                        new FakeObfuscatedTag("ru-RU", null),
                                        "ru"),
                                subtype)));

        GboardOcrUiRuntime.onKeyboardActivated(peer);
        Assert.assertEquals("ru-RU", GboardOcrRuntime.resolveActiveLanguageTag());
        Assert.assertEquals(OcrScript.CYRILLIC, GboardOcrRuntime.resolveEffectiveScript(context));

        View pill = peer.parentContainer.findViewWithTag(GboardOcrUiRuntime.PILL_TAG);
        Assert.assertNotNull(pill);
        TextView modeView = (TextView) pill.findViewWithTag(GboardOcrUiRuntime.PILL_MODE_TAG);
        TextView detailView = (TextView) pill.findViewWithTag(GboardOcrUiRuntime.PILL_DETAIL_TAG);
        Assert.assertNotNull(modeView);
        Assert.assertNotNull(detailView);
        Assert.assertTrue(modeView.getText().toString().contains("PP-OCR"));
        Assert.assertTrue(detailView.getText().toString().contains("Cyrillic (RU)"));

        // Status banner renders and updates in place, then cleans up cleanly.
        GboardOcrUiRuntime.showStatusBanner("Downloading cyrillic: 42%", false);
        TextView banner = (TextView) peer.parentContainer.findViewWithTag(
                GboardOcrUiRuntime.STATUS_BANNER_TAG);
        Assert.assertNotNull(banner);
        Assert.assertEquals("Downloading cyrillic: 42%", banner.getText().toString());
        Assert.assertEquals(View.VISIBLE, banner.getVisibility());

        GboardOcrUiRuntime.showStatusBanner("Google Cloud Vision API key is required", true);
        Assert.assertEquals(
                "Google Cloud Vision API key is required",
                banner.getText().toString());

        pill.performClick();
        PopupWindow popup = GboardOcrUiRuntime.getActivePopupForTesting(peer);
        Assert.assertNotNull(popup);
        Assert.assertNotNull(popup.getContentView().findViewWithTag("ocr_open_settings"));
        Assert.assertNotNull(popup.getContentView().findViewWithTag("ocr_script_cyrillic"));

        GboardOcrUiRuntime.hideStatusBanner();
        Assert.assertNull(peer.parentContainer.findViewWithTag(GboardOcrUiRuntime.STATUS_BANNER_TAG));

        GboardOcrUiRuntime.onKeyboardDeactivated(peer);

        // When ImeDef is absent on entry, falls back to InputMethodSubtype locale.
        InputMethodSubtype ruSubtype = new InputMethodSubtype.InputMethodSubtypeBuilder()
                .setSubtypeLocale("ru_RU")
                .build();
        FakePeerWithLiveKeyboard subtypePeer = new FakePeerWithLiveKeyboard(
                context,
                new FakeLiveDelegate(new FakeLiveEntry(null, ruSubtype)));
        Assert.assertEquals("ru_RU", GboardOcrRuntime.extractLanguageTagFromPeer(subtypePeer));
    }

    @Test
    public void wrapRecognizerHandlesPresentEmptyAndNullOptionalsAndRunsOfflinePpOcr()
            throws Exception {
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDef("ru-RU"));
        Executor immediate = new Executor() {
            @Override
            public void execute(Runnable command) {
                command.run();
            }
        };
        GboardOcrRuntime.setExecutorsForTesting(immediate, immediate);

        PpOcrEngine stubEngine = createStubCyrillicPpOcrEngine();
        GboardOcrRuntime.setPpOcrEngineForTesting(stubEngine);

        FakeStockRecognizer stock = new FakeStockRecognizer();
        Object wrappedPresent = GboardOcrRuntime.wrapRecognizer(
                FakeOptional.of(stock),
                FakeTextRecognizer.class);
        Assert.assertTrue(wrappedPresent instanceof FakeOptional<?>);
        FakeOptional<?> optPresent = (FakeOptional<?>) wrappedPresent;
        Assert.assertTrue(optPresent.isPresent());
        FakeTextRecognizer proxy = (FakeTextRecognizer) optPresent.get();

        Bitmap bitmap = createSolidBitmap(160, 64);
        GboardOcrBridgeTest.FakeTaskImpl task = proxy.b(new FakeInputImage(bitmap));
        Assert.assertNotNull(task);
        Assert.assertNull(task.exception);
        Assert.assertTrue(task.result instanceof GboardOcrBridgeTest.FakeText);
        GboardOcrBridgeTest.FakeText text = (GboardOcrBridgeTest.FakeText) task.result;
        Assert.assertEquals(1, text.blocks.size());
        GboardOcrBridgeTest.FakeTextBlock block =
                (GboardOcrBridgeTest.FakeTextBlock) text.blocks.get(0);
        Assert.assertEquals("Привет", block.text);
        Assert.assertEquals(0, stock.callCount);

        proxy.close();
        Assert.assertTrue(stock.closed);

        // Re-set engine after close and verify empty FakeOptional, empty java.util.Optional, and null.
        GboardOcrRuntime.setPpOcrEngineForTesting(createStubCyrillicPpOcrEngine());
        Object wrappedEmpty = GboardOcrRuntime.wrapRecognizer(
                FakeOptional.empty(),
                FakeTextRecognizer.class);
        Assert.assertTrue(((FakeOptional<?>) wrappedEmpty).isPresent());
        FakeTextRecognizer emptyProxy =
                (FakeTextRecognizer) ((FakeOptional<?>) wrappedEmpty).get();
        GboardOcrBridgeTest.FakeTaskImpl emptyStockTask =
                emptyProxy.b(new FakeInputImage(bitmap));
        Assert.assertNotNull(emptyStockTask.result);
        Assert.assertNull(emptyStockTask.exception);

        Object wrappedJavaOpt = GboardOcrRuntime.wrapRecognizer(
                Optional.empty(),
                FakeTextRecognizer.class);
        Assert.assertTrue(wrappedJavaOpt instanceof Optional<?>);
        Assert.assertTrue(((Optional<?>) wrappedJavaOpt).isPresent());

        Object wrappedNull = GboardOcrRuntime.wrapRecognizer(null, FakeTextRecognizer.class);
        Assert.assertNotNull(wrappedNull);

        // One-arg entrypoint never throws even when stockOptional is null or empty.
        Assert.assertNotNull(GboardOcrRuntime.wrapRecognizer(FakeOptional.empty()));
        Assert.assertNull(GboardOcrRuntime.wrapRecognizer(null));
    }

    @Test
    public void wrapRecognizerRoutesCloudModesAndStockFallbackCleanly() {
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDef("en-US"));
        Executor immediate = new Executor() {
            @Override
            public void execute(Runnable command) {
                command.run();
            }
        };
        GboardOcrRuntime.setExecutorsForTesting(immediate, immediate);

        GboardOcrRuntime.setCloudClientsForTesting(
                new GoogleCloudVisionOcrClient(new OcrHttpClient() {
                    @Override
                    public HttpResponse postJson(
                            String url,
                            Map<String, String> headers,
                            String jsonBody) {
                        String visionJson = "{"
                                + "\"responses\":[{"
                                + "  \"fullTextAnnotation\":{"
                                + "    \"pages\":[{"
                                + "      \"blocks\":[{"
                                + "        \"paragraphs\":[{"
                                + "          \"words\":[{"
                                + "            \"boundingBox\":{\"vertices\":[{\"x\":10,\"y\":10},{\"x\":80,\"y\":10},{\"x\":80,\"y\":30},{\"x\":10,\"y\":30}]},"
                                + "            \"symbols\":[{\"text\":\"G\"},{\"text\":\"o\"}]"
                                + "          }]"
                                + "        }]"
                                + "      }]"
                                + "    }]"
                                + "  }"
                                + "}]"
                                + "}";
                        return new HttpResponse(200, visionJson);
                    }
                }),
                new OpenAiVisionOcrClient(new OcrHttpClient() {
                    @Override
                    public HttpResponse postJson(
                            String url,
                            Map<String, String> headers,
                            String jsonBody) {
                        return new HttpResponse(
                                200,
                                "{\"choices\":[{\"message\":{\"content\":"
                                        + "\"{\\\"lines\\\":[{\\\"text\\\":\\\"OpenAI\\\",\\\"box\\\":[100,100,300,600]}]}\"}}]}");
                    }
                }));

        FakeStockRecognizer stock = new FakeStockRecognizer();
        stock.nextTask = new GboardOcrBridgeTest.FakeTaskImpl();
        FakeTextRecognizer proxy = (FakeTextRecognizer) ((FakeOptional<?>)
                GboardOcrRuntime.wrapRecognizer(FakeOptional.of(stock), FakeTextRecognizer.class))
                .get();

        Bitmap bitmap = createSolidBitmap(120, 60);

        // Missing Google Vision key fails cleanly.
        GboardOcrSettings.writeMode(context, OcrMode.CLOUD_GOOGLE_VISION);
        GboardOcrBridgeTest.FakeTaskImpl missingKeyTask = proxy.b(new FakeInputImage(bitmap));
        Assert.assertNotNull(missingKeyTask.exception);
        Assert.assertNull(missingKeyTask.result);

        // Valid Google Vision key succeeds.
        GboardOcrSettings.writeGoogleVisionApiKey(context, "AIzaTestKey");
        GboardOcrBridgeTest.FakeTaskImpl visionTask = proxy.b(new FakeInputImage(bitmap));
        Assert.assertNull(visionTask.exception);
        GboardOcrBridgeTest.FakeText visionText = (GboardOcrBridgeTest.FakeText) visionTask.result;
        Assert.assertEquals("Go", ((GboardOcrBridgeTest.FakeTextBlock) visionText.blocks.get(0)).text);

        // OpenAI mode succeeds even with empty key.
        GboardOcrSettings.writeMode(context, OcrMode.CLOUD_OPENAI);
        GboardOcrBridgeTest.FakeTaskImpl openAiTask = proxy.b(new FakeInputImage(bitmap));
        Assert.assertNull(openAiTask.exception);
        GboardOcrBridgeTest.FakeText openAiText = (GboardOcrBridgeTest.FakeText) openAiTask.result;
        Assert.assertEquals("OpenAI", ((GboardOcrBridgeTest.FakeTextBlock) openAiText.blocks.get(0)).text);

        // Stock ML Kit delegates when present.
        GboardOcrSettings.writeMode(context, OcrMode.STOCK_MLKIT);
        GboardOcrBridgeTest.FakeTaskImpl delegated = proxy.b(new FakeInputImage(bitmap));
        Assert.assertSame(stock.nextTask, delegated);
        Assert.assertEquals(1, stock.callCount);

        // Stock ML Kit fails cleanly when stock recognizer is empty.
        FakeTextRecognizer emptyStockProxy = (FakeTextRecognizer) ((FakeOptional<?>)
                GboardOcrRuntime.wrapRecognizer(FakeOptional.empty(), FakeTextRecognizer.class))
                .get();
        GboardOcrBridgeTest.FakeTaskImpl unavailableTask =
                emptyStockProxy.b(new FakeInputImage(bitmap));
        Assert.assertNull(unavailableTask.result);
        Assert.assertNotNull(unavailableTask.exception);
    }

    @Test
    public void generationTokenDropsStaleRerunResultsOnRapidScriptSwitchAndNewCapture()
            throws Exception {
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDef("ru-RU"));
        final Queue<Runnable> pendingBg = new ArrayDeque<Runnable>();
        Executor manualBg = new Executor() {
            @Override
            public void execute(Runnable command) {
                pendingBg.add(command);
            }
        };
        Executor immediateMain = new Executor() {
            @Override
            public void execute(Runnable command) {
                command.run();
            }
        };
        GboardOcrRuntime.setExecutorsForTesting(manualBg, immediateMain);

        final FakeCapturePeer peer = new FakeCapturePeer(context);
        final FakeOnSuccessListener listener = new FakeOnSuccessListener();
        GboardOcrSettings.writeMode(context, OcrMode.CLOUD_OPENAI);
        final int[] callIndex = new int[] { 0 };
        GboardOcrRuntime.setCloudClientsForTesting(
                new GoogleCloudVisionOcrClient(),
                new OpenAiVisionOcrClient(new OcrHttpClient() {
                    @Override
                    public HttpResponse postJson(
                            String url,
                            Map<String, String> headers,
                            String jsonBody) {
                        callIndex[0]++;
                        if (callIndex[0] == 1) {
                            // Simulate a rapid script switch arriving mid-flight before this call returns.
                            GboardOcrSettings.writeOfflineScript(context, OcrScript.LATIN);
                            GboardOcrRuntime.rerunOnFrozenBitmap(peer);
                            return new HttpResponse(
                                    200,
                                    "{\"choices\":[{\"message\":{\"content\":"
                                            + "\"{\\\"lines\\\":[{\\\"text\\\":\\\"FirstStale\\\",\\\"box\\\":[100,100,300,600]}]}\"}}]}");
                        }
                        return new HttpResponse(
                                200,
                                "{\"choices\":[{\"message\":{\"content\":"
                                        + "\"{\\\"lines\\\":[{\\\"text\\\":\\\"SecondFresh\\\",\\\"box\\\":[100,100,300,600]}]}\"}}]}");
                    }
                }));

        GboardOcrRuntime.onCaptureInput(peer, new FakeInputImageMethodOnly(createSolidBitmap(120, 60)));
        GboardOcrRuntime.onCaptureSuccessListener(peer, listener);

        // Start first rerun; mid-flight inside postJson it enqueues the second rerun.
        Assert.assertTrue(GboardOcrRuntime.rerunOnFrozenBitmap(peer));
        Assert.assertEquals(1, pendingBg.size());
        pendingBg.remove().run();

        // First stale result completed inference, so it must have been dropped by generation check.
        Assert.assertEquals(0, listener.callCount);
        Assert.assertEquals(1, pendingBg.size());

        // Second fresh rerun completes and invokes listener.
        pendingBg.remove().run();
        Assert.assertEquals(1, listener.callCount);
        GboardOcrBridgeTest.FakeText resultText =
                (GboardOcrBridgeTest.FakeText) listener.lastResult;
        Assert.assertEquals(
                "SecondFresh",
                ((GboardOcrBridgeTest.FakeTextBlock) resultText.blocks.get(0)).text);

        // New capture invalidates an in-flight rerun started before the capture.
        Assert.assertTrue(GboardOcrRuntime.rerunOnFrozenBitmap(peer));
        GboardOcrRuntime.onCaptureInput(peer, new FakeInputImage(createSolidBitmap(120, 60)));
        pendingBg.remove().run();
        Assert.assertEquals(1, listener.callCount);

        // Verify named onSuccess method preference over generic methods.
        FakeNamedSuccessListener namedListener = new FakeNamedSuccessListener();
        Assert.assertTrue(GboardOcrRuntime.invokeSuccessListener(namedListener, resultText));
        Assert.assertEquals(1, namedListener.onSuccessCount);
        Assert.assertEquals(0, namedListener.otherCount);
    }

    @Test
    public void uiRuntimeAttachesPillOpensQuickSwitcherAndCleansUpOnDeactivation() {
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDef("ru-RU"));
        Executor immediate = new Executor() {
            @Override
            public void execute(Runnable command) {
                command.run();
            }
        };
        GboardOcrRuntime.setExecutorsForTesting(immediate, immediate);
        GboardOcrRuntime.setCloudClientsForTesting(
                new GoogleCloudVisionOcrClient(),
                new OpenAiVisionOcrClient(new OcrHttpClient() {
                    @Override
                    public HttpResponse postJson(
                            String url,
                            Map<String, String> headers,
                            String jsonBody) {
                        return new HttpResponse(
                                200,
                                "{\"choices\":[{\"message\":{\"content\":"
                                        + "\"{\\\"lines\\\":[{\\\"text\\\":\\\"Switched\\\",\\\"box\\\":[100,100,300,600]}]}\"}}]}");
                    }
                }));

        FakeCapturePeer peer = new FakeCapturePeer(context);
        FakeOnSuccessListener listener = new FakeOnSuccessListener();
        GboardOcrRuntime.onCaptureInput(peer, new FakeInputImage(createSolidBitmap(120, 60)));
        GboardOcrRuntime.onCaptureSuccessListener(peer, listener);

        // Idempotent activation attaches exactly one pill onto PreviewView's FrameLayout parent.
        GboardOcrUiRuntime.onKeyboardActivated(peer);
        GboardOcrUiRuntime.onKeyboardActivated(peer);
        View pill = peer.parentContainer.findViewWithTag("pixelboard_ocr_switcher_pill");
        Assert.assertNotNull(pill);
        Assert.assertEquals(View.VISIBLE, pill.getVisibility());
        Assert.assertEquals(2, peer.parentContainer.getChildCount());

        // Clicking pill opens quick switcher popup; selecting OpenAI persists, updates pill, and reruns.
        pill.performClick();
        PopupWindow popup = GboardOcrUiRuntime.getActivePopupForTesting(peer);
        Assert.assertNotNull(popup);
        View openAiOption = popup.getContentView().findViewWithTag("ocr_mode_cloud_openai");
        Assert.assertNotNull(openAiOption);
        openAiOption.performClick();

        Assert.assertEquals(OcrMode.CLOUD_OPENAI, GboardOcrSettings.readMode(context));
        Assert.assertEquals(1, listener.callCount);

        // Reopen popup and select offline Cyrillic script; switches back to OFFLINE_PPOCR and reruns.
        try {
            GboardOcrRuntime.setPpOcrEngineForTesting(createStubCyrillicPpOcrEngine());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        pill.performClick();
        PopupWindow scriptPopup = GboardOcrUiRuntime.getActivePopupForTesting(peer);
        Assert.assertNotNull(scriptPopup);
        View cyrillicOption = scriptPopup.getContentView().findViewWithTag("ocr_script_cyrillic");
        Assert.assertNotNull(cyrillicOption);
        cyrillicOption.performClick();
        Assert.assertEquals(OcrScript.CYRILLIC, GboardOcrSettings.readOfflineScript(context));
        Assert.assertEquals(OcrMode.OFFLINE_PPOCR, GboardOcrSettings.readMode(context));
        Assert.assertEquals(2, listener.callCount);

        // Deactivation dismisses popup, detaches pill, and clears session state.
        pill.performClick();
        Assert.assertNotNull(GboardOcrUiRuntime.getActivePopupForTesting(peer));
        GboardOcrUiRuntime.onKeyboardDeactivated(peer);

        Assert.assertNull(GboardOcrUiRuntime.getActivePopupForTesting(peer));
        Assert.assertNull(peer.parentContainer.findViewWithTag("pixelboard_ocr_switcher_pill"));
        Assert.assertFalse(GboardOcrRuntime.rerunOnFrozenBitmap(peer));

        // Disabled camera switcher hides/removes pill.
        GboardOcrSettings.writeCameraSwitcherEnabled(context, false);
        GboardOcrUiRuntime.onKeyboardActivated(peer);
        Assert.assertNull(peer.parentContainer.findViewWithTag("pixelboard_ocr_switcher_pill"));
    }

    @Test
    public void uiRuntimeAttachesInsidePreviewViewWhenParentIsNotFrameOrRelativeAndSupportsFallback() {
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDef("en-US"));

        FakePeerWithLinearParent linearPeer = new FakePeerWithLinearParent(context);
        GboardOcrUiRuntime.onKeyboardActivated(linearPeer);
        Assert.assertNotNull(
                linearPeer.previewView.findViewWithTag("pixelboard_ocr_switcher_pill"));
        Assert.assertEquals(1, linearPeer.previewView.getChildCount());
        GboardOcrUiRuntime.onKeyboardDeactivated(linearPeer);
        Assert.assertNull(
                linearPeer.previewView.findViewWithTag("pixelboard_ocr_switcher_pill"));

        FakePeerFallbackContainerOnly fallbackPeer = new FakePeerFallbackContainerOnly(context);
        GboardOcrUiRuntime.onKeyboardActivated(fallbackPeer);
        Assert.assertNotNull(
                fallbackPeer.container.findViewWithTag("pixelboard_ocr_switcher_pill"));
        GboardOcrUiRuntime.onKeyboardDeactivated(fallbackPeer);
        Assert.assertNull(
                fallbackPeer.container.findViewWithTag("pixelboard_ocr_switcher_pill"));
    }

    @Test
    public void uiRuntimePlacesPillBottomRightAvoidsInsertPanelAndPlacesBannerTopCenter() {
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDef("ru-RU"));

        FakePeerWithRelativeLayout relativePeer = new FakePeerWithRelativeLayout(context);
        GboardOcrUiRuntime.onKeyboardActivated(relativePeer);

        View relativePill = relativePeer.rootContainer.findViewWithTag(GboardOcrUiRuntime.PILL_TAG);
        Assert.assertNotNull(relativePill);
        RelativeLayout.LayoutParams pillParams =
                (RelativeLayout.LayoutParams) relativePill.getLayoutParams();
        int[] pillRules = pillParams.getRules();
        Assert.assertNotEquals(0, pillRules[RelativeLayout.ALIGN_PARENT_BOTTOM]);
        Assert.assertTrue(
                pillRules[RelativeLayout.ALIGN_PARENT_END] != 0
                        || pillRules[RelativeLayout.ALIGN_PARENT_RIGHT] != 0);
        Assert.assertEquals(0, pillRules[RelativeLayout.ALIGN_PARENT_LEFT]);
        Assert.assertEquals(0, pillRules[RelativeLayout.ALIGN_PARENT_TOP]);

        GboardOcrUiRuntime.showStatusBanner("Downloading cyrillic: 10%", false);
        View relativeBanner = relativePeer.rootContainer.findViewWithTag(
                GboardOcrUiRuntime.STATUS_BANNER_TAG);
        Assert.assertNotNull(relativeBanner);
        RelativeLayout.LayoutParams bannerParams =
                (RelativeLayout.LayoutParams) relativeBanner.getLayoutParams();
        int[] bannerRules = bannerParams.getRules();
        Assert.assertNotEquals(0, bannerRules[RelativeLayout.ALIGN_PARENT_TOP]);
        Assert.assertNotEquals(0, bannerRules[RelativeLayout.CENTER_HORIZONTAL]);
        Assert.assertEquals(0, bannerRules[RelativeLayout.ALIGN_PARENT_END]);
        GboardOcrUiRuntime.hideStatusBanner();

        // When the bottom .ocr_insert_panel appears, pill shifts upward; hiding restores Y = 0.
        Assert.assertEquals(0f, relativePill.getTranslationY(), 0.01f);
        relativePeer.insertPanel.setVisibility(View.VISIBLE);
        GboardOcrUiRuntime.syncInsertPanelOffsetForTesting(relativePeer);
        Assert.assertTrue(relativePill.getTranslationY() < 0f);
        relativePeer.insertPanel.setVisibility(View.GONE);
        GboardOcrUiRuntime.syncInsertPanelOffsetForTesting(relativePeer);
        Assert.assertEquals(0f, relativePill.getTranslationY(), 0.01f);

        // Popup rotates chevron on open, exposes all modes, scripts, and settings chip.
        View chevron = relativePill.findViewWithTag(GboardOcrUiRuntime.PILL_CHEVRON_TAG);
        Assert.assertNotNull(chevron);
        Assert.assertEquals(0f, chevron.getRotation(), 0.01f);

        relativePill.performClick();
        PopupWindow popup = GboardOcrUiRuntime.getActivePopupForTesting(relativePeer);
        Assert.assertNotNull(popup);
        Assert.assertEquals(180f, chevron.getRotation(), 0.01f);

        View content = popup.getContentView();
        Assert.assertNotNull(content.findViewWithTag("ocr_open_settings"));
        for (OcrMode mode : OcrMode.values()) {
            Assert.assertNotNull(
                    "Missing mode row: " + mode.wireValue(),
                    content.findViewWithTag("ocr_mode_" + mode.wireValue()));
        }
        for (OcrScript script : OcrScript.values()) {
            Assert.assertNotNull(
                    "Missing script chip: " + script.wireValue(),
                    content.findViewWithTag("ocr_script_" + script.wireValue()));
        }

        // Switching to custom OpenAI model updates pill mode + detail lines cleanly.
        GboardOcrSettings.writeOpenAiModel(context, "qwen2.5-vl");
        content.findViewWithTag("ocr_mode_" + OcrMode.CLOUD_OPENAI.wireValue()).performClick();
        Assert.assertEquals(0f, chevron.getRotation(), 0.01f);
        TextView modeView = (TextView) relativePill.findViewWithTag(GboardOcrUiRuntime.PILL_MODE_TAG);
        TextView detailView =
                (TextView) relativePill.findViewWithTag(GboardOcrUiRuntime.PILL_DETAIL_TAG);
        Assert.assertEquals("OpenAI", modeView.getText().toString());
        Assert.assertEquals("qwen2.5-vl", detailView.getText().toString());

        GboardOcrUiRuntime.onKeyboardDeactivated(relativePeer);
        Assert.assertNull(relativePeer.rootContainer.findViewWithTag(GboardOcrUiRuntime.PILL_TAG));

        // FrameLayout host also anchors pill bottom-right and banner top-center.
        FakeCapturePeer framePeer = new FakeCapturePeer(context);
        GboardOcrUiRuntime.onKeyboardActivated(framePeer);
        View framePill = framePeer.parentContainer.findViewWithTag(GboardOcrUiRuntime.PILL_TAG);
        FrameLayout.LayoutParams framePillParams =
                (FrameLayout.LayoutParams) framePill.getLayoutParams();
        Assert.assertEquals(Gravity.BOTTOM | Gravity.END, framePillParams.gravity);

        GboardOcrUiRuntime.showStatusBanner("Ready", false);
        View frameBanner = framePeer.parentContainer.findViewWithTag(
                GboardOcrUiRuntime.STATUS_BANNER_TAG);
        FrameLayout.LayoutParams frameBannerParams =
                (FrameLayout.LayoutParams) frameBanner.getLayoutParams();
        Assert.assertEquals(Gravity.TOP | Gravity.CENTER_HORIZONTAL, frameBannerParams.gravity);
        GboardOcrUiRuntime.onKeyboardDeactivated(framePeer);
    }

    @Test
    public void stockMlKitRerunAttachesListenerSafelyAndReconstructsGcInputImage()
            throws Exception {
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDef("en-US"));
        GboardOcrSettings.writeMode(context, OcrMode.STOCK_MLKIT);

        GboardOcrBridgeTest.FakeTaskImpl completedTask = new GboardOcrBridgeTest.FakeTaskImpl();
        Object expectedText = new GboardOcrBridgeTest.FakeText(Collections.emptyList());
        completedTask.q(expectedText);

        FakeStockRecognizer stock = new FakeStockRecognizer();
        stock.nextTask = completedTask;
        FakeTextRecognizer proxy = (FakeTextRecognizer) ((FakeOptional<?>)
                GboardOcrRuntime.wrapRecognizer(FakeOptional.of(stock), FakeTextRecognizer.class))
                .get();

        FakeCapturePeer peer = new FakeCapturePeer(context);
        CallbackSuccessListener listener = new CallbackSuccessListener();

        WeakReference<Object> imageRef = captureEphemeralInputImage(peer, createSolidBitmap(80, 40));
        GboardOcrRuntime.onCaptureSuccessListener(peer, listener);

        // Initial rerun exercises attached listener without invoking trySetResult(d).
        Assert.assertTrue(GboardOcrRuntime.rerunOnFrozenBitmap(peer));
        Assert.assertFalse(completedTask.tryResultCalled);
        Assert.assertEquals(1, listener.callCount);
        Assert.assertSame(expectedText, listener.lastResult);

        // Drop InputImage via GC and verify rerun reconstructs FakeInputImage from frozenBitmap.
        awaitGc(imageRef);
        Assert.assertNull(imageRef.get());

        GboardOcrBridgeTest.FakeTaskImpl secondTask = new GboardOcrBridgeTest.FakeTaskImpl();
        secondTask.q(expectedText);
        stock.nextTask = secondTask;

        Assert.assertTrue(GboardOcrRuntime.rerunOnFrozenBitmap(peer));
        Assert.assertFalse(secondTask.tryResultCalled);
        Assert.assertEquals(2, listener.callCount);
        Assert.assertSame(expectedText, listener.lastResult);

        // Verify void-returning listener registration method (like Lmgt;.n(Lmgp;)V).
        FakeVoidTask voidTask = new FakeVoidTask();
        voidTask.result = expectedText;
        FakeVoidTaskStockRecognizer voidStock = new FakeVoidTaskStockRecognizer();
        voidStock.nextVoidTask = voidTask;
        FakeVoidTaskRecognizer voidProxy = (FakeVoidTaskRecognizer) ((FakeOptional<?>)
                GboardOcrRuntime.wrapRecognizer(
                        FakeOptional.of(voidStock), FakeVoidTaskRecognizer.class)).get();
        Assert.assertNotNull(voidProxy);
        voidProxy.b(new FakeInputImage(createSolidBitmap(80, 40)));

        Assert.assertTrue(GboardOcrRuntime.rerunOnFrozenBitmap(peer));
        Assert.assertFalse(voidTask.tryResultCalled);
        Assert.assertEquals(3, listener.callCount);
    }

    @Test
    public void proxyCloseDetachesAndClosesPpOcrEngineAsynchronouslyAndClearsStockRef()
            throws Exception {
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDef("ru-RU"));
        final Queue<Runnable> pendingBg = new ArrayDeque<Runnable>();
        Executor manualBg = new Executor() {
            @Override
            public void execute(Runnable command) {
                pendingBg.add(command);
            }
        };
        GboardOcrRuntime.setExecutorsForTesting(manualBg, null);

        final boolean[] engineClosed = new boolean[] { false };
        PpOcrEngine cachedEngine = createSpyPpOcrEngine(engineClosed);
        GboardOcrRuntime.setCachedPpOcrEngineForTesting(cachedEngine);

        FakeStockRecognizer stock = new FakeStockRecognizer();
        FakeTextRecognizer proxy = (FakeTextRecognizer) ((FakeOptional<?>)
                GboardOcrRuntime.wrapRecognizer(FakeOptional.of(stock), FakeTextRecognizer.class))
                .get();

        proxy.close();

        Assert.assertTrue(stock.closed);
        Assert.assertFalse(engineClosed[0]);
        Assert.assertEquals(1, pendingBg.size());
        Assert.assertNull(GboardOcrRuntime.getLastStockRecognizerForTesting());

        pendingBg.remove().run();
        Assert.assertTrue(engineClosed[0]);
    }

    @Test
    public void peerSessionDoesNotPinPeerInWeakHashMapAndRebuildsListenerAfterGc()
            throws Exception {
        GboardOcrRuntime.onOcrExtensionOpen(context, new FakeImeDef("en-US"));
        Executor immediate = new Executor() {
            @Override
            public void execute(Runnable command) {
                command.run();
            }
        };
        GboardOcrRuntime.setExecutorsForTesting(immediate, immediate);
        GboardOcrRuntime.setCloudClientsForTesting(
                new GoogleCloudVisionOcrClient(),
                new OpenAiVisionOcrClient(new OcrHttpClient() {
                    @Override
                    public HttpResponse postJson(
                            String url,
                            Map<String, String> headers,
                            String jsonBody) {
                        return new HttpResponse(
                                200,
                                "{\"choices\":[{\"message\":{\"content\":"
                                        + "\"{\\\"lines\\\":[{\\\"text\\\":\\\"Rebuilt\\\",\\\"box\\\":[100,100,300,600]}]}\"}}]}");
                    }
                }));
        GboardOcrSettings.writeMode(context, OcrMode.CLOUD_OPENAI);

        // Even when deactivation is skipped, inner listener referencing peer must not pin peer.
        WeakReference<Object> peerRef = createAndRegisterEphemeralPeerWithInnerListener();
        awaitGc(peerRef);
        Assert.assertNull(peerRef.get());

        // When peer stays alive and GC collects the inner listener, rerun rebuilds it via <init>(peer).
        FakeCapturePeerWithInnerListener livePeer = new FakeCapturePeerWithInnerListener(context);
        GboardOcrRuntime.onCaptureInput(
                livePeer, new FakeInputImage(createSolidBitmap(120, 60)));
        WeakReference<Object> listenerRef = attachEphemeralInnerListener(livePeer);
        awaitGc(listenerRef);
        Assert.assertNull(listenerRef.get());

        Assert.assertTrue(GboardOcrRuntime.rerunOnFrozenBitmap(livePeer));
        Assert.assertEquals(1, livePeer.callbackCount);
        GboardOcrBridgeTest.FakeText rebuiltText =
                (GboardOcrBridgeTest.FakeText) livePeer.lastResult;
        Assert.assertEquals(
                "Rebuilt",
                ((GboardOcrBridgeTest.FakeTextBlock) rebuiltText.blocks.get(0)).text);
    }

    private WeakReference<Object> captureEphemeralInputImage(Object peer, Bitmap bitmap) {
        FakeInputImage ephemeral = new FakeInputImage(bitmap);
        GboardOcrRuntime.onCaptureInput(peer, ephemeral);
        return new WeakReference<Object>(ephemeral);
    }

    private WeakReference<Object> createAndRegisterEphemeralPeerWithInnerListener() {
        FakeCapturePeerWithInnerListener ephemeralPeer =
                new FakeCapturePeerWithInnerListener(context);
        GboardOcrRuntime.onCaptureInput(
                ephemeralPeer, new FakeInputImage(createSolidBitmap(80, 40)));
        GboardOcrRuntime.onCaptureSuccessListener(
                ephemeralPeer, ephemeralPeer.createInnerListener());
        return new WeakReference<Object>(ephemeralPeer);
    }

    private WeakReference<Object> attachEphemeralInnerListener(
            FakeCapturePeerWithInnerListener peer) {
        GboardOcrBridgeTest.FakeOnSuccessCallback listener = peer.createInnerListener();
        GboardOcrRuntime.onCaptureSuccessListener(peer, listener);
        return new WeakReference<Object>(listener);
    }

    private static void awaitGc(WeakReference<?> ref) throws InterruptedException {
        for (int i = 0; i < 40 && ref.get() != null; i++) {
            System.gc();
            System.runFinalization();
            Thread.sleep(10L);
        }
    }

    private PpOcrEngine createSpyPpOcrEngine(final boolean[] closedFlag) throws IOException {
        File cacheDir = tempFolder.newFolder();
        OcrScript.ModelSpec detSpec = new OcrScript.ModelSpec(
                "det", "test/det", 4L, sha256Placeholder(), false);
        OcrScript.ModelSpec recSpec = new OcrScript.ModelSpec(
                "cyrillic", "test/cyr", 4L, sha256Placeholder(), true);
        writeFakeModelFiles(cacheDir, detSpec, false);
        writeFakeModelFiles(cacheDir, recSpec, true);
        GboardOcrModelManager modelManager = new GboardOcrModelManager(
                cacheDir,
                null,
                new GboardOcrModelManager.SpecResolver() {
                    @Override
                    public OcrScript.ModelSpec detector() {
                        return detSpec;
                    }

                    @Override
                    public OcrScript.ModelSpec recognizer(OcrScript script) {
                        return recSpec;
                    }
                });
        return new PpOcrEngine(modelManager, new OcrInferenceBackend() {
            @Override
            public float[] runDetector(File modelFile, float[] chwInput, int width, int height) {
                return new float[width * height];
            }

            @Override
            public float[][] runRecognizer(File modelFile, float[] chwInput, int width, int height) {
                return new float[0][0];
            }

            @Override
            public void close() {
                closedFlag[0] = true;
            }
        });
    }

    private PpOcrEngine createStubCyrillicPpOcrEngine() throws IOException {
        File cacheDir = tempFolder.newFolder();
        OcrScript.ModelSpec detSpec = new OcrScript.ModelSpec(
                "det", "test/det", 4L, sha256Placeholder(), false);
        OcrScript.ModelSpec recSpec = new OcrScript.ModelSpec(
                "cyrillic", "test/cyr", 4L, sha256Placeholder(), true);

        writeFakeModelFiles(cacheDir, detSpec, false);
        writeFakeModelFiles(cacheDir, recSpec, true);

        GboardOcrModelManager modelManager = new GboardOcrModelManager(
                cacheDir,
                null,
                new GboardOcrModelManager.SpecResolver() {
                    @Override
                    public OcrScript.ModelSpec detector() {
                        return detSpec;
                    }

                    @Override
                    public OcrScript.ModelSpec recognizer(OcrScript script) {
                        return recSpec;
                    }
                });

        OcrInferenceBackend stubBackend = new OcrInferenceBackend() {
            @Override
            public float[] runDetector(File modelFile, float[] chwInput, int width, int height) {
                float[] probMap = new float[width * height];
                for (int y = 4; y < Math.min(height - 4, 24); y++) {
                    for (int x = 4; x < Math.min(width - 4, 80); x++) {
                        probMap[y * width + x] = 0.95f;
                    }
                }
                return probMap;
            }

            @Override
            public float[][] runRecognizer(File modelFile, float[] chwInput, int width, int height) {
                // Dict indices: 1=П, 2=р, 3=и, 4=в, 5=е, 6=т
                float[][] logits = new float[6][8];
                for (int t = 0; t < 6; t++) {
                    logits[t][t + 1] = 10.0f;
                }
                return logits;
            }

            @Override
            public void close() {
            }
        };

        return new PpOcrEngine(modelManager, stubBackend);
    }

    private static void writeFakeModelFiles(
            File cacheDir,
            OcrScript.ModelSpec spec,
            boolean withDict) throws IOException {
        File dir = new File(cacheDir, spec.key);
        Assert.assertTrue(dir.mkdirs() || dir.isDirectory());
        try (FileOutputStream out = new FileOutputStream(new File(dir, "inference.onnx"))) {
            out.write(new byte[] { 1, 2, 3, 4 });
        }
        if (withDict) {
            String yaml = "PostProcess:\n"
                    + "  character_dict:\n"
                    + "  - П\n"
                    + "  - р\n"
                    + "  - и\n"
                    + "  - в\n"
                    + "  - е\n"
                    + "  - т\n";
            try (FileOutputStream out = new FileOutputStream(new File(dir, "inference.yml"))) {
                out.write(yaml.getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    private static String sha256Placeholder() {
        return "0000000000000000000000000000000000000000000000000000000000000000";
    }

    private static Bitmap createSolidBitmap(int width, int height) {
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        return bitmap;
    }
}
