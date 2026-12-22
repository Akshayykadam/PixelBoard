package com.akshaykadam.pixelboard.extension.ocr;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.InputMethodSubtype;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Runtime entrypoints, recognizer proxy router, and generation-guarded capture session store
 * connecting Gboard's Scan Text hooks to offline PP-OCRv5 and cloud vision engines.
 */
public final class GboardOcrRuntime {
    private static final String TAG = "PixelBoardOcrRuntime";
    private static final String TEXT_RECOGNIZER_CLASS =
            "com.google.mlkit.vision.text.TextRecognizer";
    private static final String DESUGARED_OPTIONAL_CLASS = "j$.util.Optional";
    private static final Pattern BCP47_TAG_PATTERN =
            Pattern.compile("^[a-zA-Z]{2,3}(?:[-_][a-zA-Z0-9]{1,8})*$");

    private static final Object ENGINE_LOCK = new Object();
    private static final WeakHashMap<Object, PeerCaptureSession> SESSIONS =
            new WeakHashMap<Object, PeerCaptureSession>();

    private static final ExecutorService DEFAULT_BACKGROUND_EXECUTOR =
            Executors.newSingleThreadExecutor(new ThreadFactory() {
                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable, "PixelBoardOcrWorker");
                    thread.setDaemon(true);
                    return thread;
                }
            });

    private static volatile Context applicationContext;
    private static volatile String activeLanguageTag;
    private static volatile GboardOcrBridge bridge;

    private static PpOcrEngine cachedPpOcrEngine;
    private static volatile PpOcrEngine testPpOcrEngine;
    private static volatile GoogleCloudVisionOcrClient googleVisionClient =
            new GoogleCloudVisionOcrClient();
    private static volatile OpenAiVisionOcrClient openAiVisionClient =
            new OpenAiVisionOcrClient();

    private static volatile Executor backgroundExecutor = DEFAULT_BACKGROUND_EXECUTOR;
    private static volatile Executor mainExecutor;

    private static volatile Object lastStockRecognizer;
    private static volatile Method lastStockProcessMethod;

    private GboardOcrRuntime() {
    }

    public static void onOcrExtensionOpen(Context context, Object imeDef) {
        updateApplicationContext(context);
        String extracted = extractLanguageTagFromImeDef(imeDef);
        if (extracted != null) {
            activeLanguageTag = extracted;
        }
        Log.i(TAG, "onOcrExtensionOpen extracted tag=" + extracted
                + ", activeLanguageTag=" + activeLanguageTag);
    }

    public static void registerOcrTypes(
            Class<?> taskImplClass,
            Class<?> textClass,
            Class<?> blockClass,
            Class<?> lineClass,
            Class<?> elementClass) {
        bridge = GboardOcrBridge.create(
                taskImplClass, textClass, blockClass, lineClass, elementClass);
    }

    public static Object wrapRecognizer(Object stockOptional) {
        Class<?> recognizerInterface = resolveRecognizerInterface(stockOptional);
        return wrapRecognizer(stockOptional, recognizerInterface);
    }

    static Object wrapRecognizer(Object stockOptional, Class<?> recognizerInterface) {
        Object stockRecognizer = unwrapOptional(stockOptional);
        if (stockRecognizer != null) {
            lastStockRecognizer = stockRecognizer;
        }
        if (recognizerInterface == null) {
            Log.w(TAG, "Unable to resolve ML Kit TextRecognizer interface; returning stock optional");
            return stockOptional;
        }

        ClassLoader proxyLoader = recognizerInterface.getClassLoader();
        if (proxyLoader == null) {
            proxyLoader = GboardOcrRuntime.class.getClassLoader();
        }
        Method processMethod = resolveProcessMethod(recognizerInterface);
        if (processMethod != null) {
            lastStockProcessMethod = processMethod;
        }
        Object proxy = Proxy.newProxyInstance(
                proxyLoader,
                new Class<?>[] { recognizerInterface },
                new RecognizerInvocationHandler(stockRecognizer));
        return wrapInOptional(stockOptional, proxy, proxyLoader);
    }

    public static void onCaptureInput(Object peer, Object inputImage) {
        if (peer == null || inputImage == null) {
            return;
        }
        refreshActiveLanguageTagFromPeer(peer);
        Bitmap rawBitmap = extractBitmap(inputImage);
        Bitmap copy = safeCopyBitmap(rawBitmap);
        if (copy == null) {
            return;
        }
        synchronized (SESSIONS) {
            PeerCaptureSession session = getOrCreateSessionLocked(peer);
            session.frozenBitmap = copy;
            session.lastInputImageRef = new WeakReference<Object>(inputImage);
            session.inputImageClass = inputImage.getClass();
            session.generation.incrementAndGet();
        }
    }

    public static void onCaptureSuccessListener(Object peer, Object onSuccessListener) {
        if (peer == null || onSuccessListener == null) {
            return;
        }
        synchronized (SESSIONS) {
            PeerCaptureSession session = getOrCreateSessionLocked(peer);
            session.onSuccessListenerRef = new WeakReference<Object>(onSuccessListener);
            session.onSuccessListenerClass = onSuccessListener.getClass();
        }
    }

    public static boolean rerunOnFrozenBitmap(final Object peer) {
        if (peer == null) {
            return false;
        }
        final GboardOcrBridge activeBridge = bridge;
        if (activeBridge == null) {
            return false;
        }

        final PeerCaptureSession session;
        final long expectedGeneration;
        final Bitmap bitmapSnapshot;
        final Object listenerSnapshot;
        final Object inputImageSnapshot;
        final Context ctx;
        final OcrMode mode;

        synchronized (SESSIONS) {
            session = SESSIONS.get(peer);
            if (session == null
                    || session.frozenBitmap == null
                    || session.frozenBitmap.isRecycled()) {
                return false;
            }
            listenerSnapshot = resolveOrRebuildSuccessListenerLocked(peer, session);
            if (listenerSnapshot == null) {
                return false;
            }
            ctx = resolveContext(peer);
            mode = GboardOcrSettings.readMode(ctx);
            expectedGeneration = session.generation.incrementAndGet();
            if (mode == OcrMode.STOCK_MLKIT) {
                Object liveImage = session.lastInputImageRef != null
                        ? session.lastInputImageRef.get()
                        : null;
                if (liveImage == null && session.inputImageClass != null) {
                    liveImage = rebuildInputImage(session.inputImageClass, session.frozenBitmap);
                    if (liveImage != null) {
                        session.lastInputImageRef = new WeakReference<Object>(liveImage);
                    }
                }
                inputImageSnapshot = liveImage;
                bitmapSnapshot = null;
            } else {
                inputImageSnapshot = null;
                bitmapSnapshot = safeCopyBitmap(session.frozenBitmap);
                if (bitmapSnapshot == null) {
                    return false;
                }
            }
        }

        if (mode == OcrMode.STOCK_MLKIT) {
            return rerunStockRecognizer(
                    ctx,
                    session,
                    expectedGeneration,
                    inputImageSnapshot,
                    listenerSnapshot);
        }

        final String languageSnapshot = activeLanguageTag;
        final OcrScript plannedScript = resolveEffectiveScript(ctx, languageSnapshot);
        Log.i(TAG, "Running OCR rerun mode=" + mode.wireValue()
                + " script=" + plannedScript.wireValue()
                + " langTag=" + languageSnapshot);
        backgroundExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (session.generation.get() != expectedGeneration) {
                        return;
                    }
                    OcrResult.OcrDocument doc =
                            recognizeBitmap(ctx, bitmapSnapshot, mode, languageSnapshot);
                    if (session.generation.get() != expectedGeneration) {
                        return;
                    }
                    final int blockCount = doc != null && doc.blocks != null ? doc.blocks.size() : 0;
                    Log.i(TAG, "OCR rerun succeeded: mode=" + mode.wireValue()
                            + " blocks=" + blockCount);
                    GboardOcrUiRuntime.hideStatusBanner();
                    final Object gboardText = activeBridge.toGboardText(doc);
                    dispatchToMainThread(new Runnable() {
                        @Override
                        public void run() {
                            if (session.generation.get() != expectedGeneration) {
                                return;
                            }
                            invokeSuccessListener(listenerSnapshot, gboardText);
                        }
                    });
                } catch (Exception error) {
                    if (session.generation.get() == expectedGeneration) {
                        String message = sanitizeErrorMessage(ctx, error);
                        Log.w(TAG, "OCR rerun failed: " + message);
                        GboardOcrUiRuntime.showStatusBanner(message, true);
                        notifyToast(ctx, message);
                    }
                } finally {
                    recycleQuietly(bitmapSnapshot);
                }
            }
        });
        return true;
    }

    static String refreshActiveLanguageTagFromPeer(Object peer) {
        String extracted = extractLanguageTagFromPeer(peer);
        if (extracted != null) {
            activeLanguageTag = extracted;
            Log.i(TAG, "Active keyboard language from peer: " + extracted);
        }
        return activeLanguageTag;
    }

    public static String resolveActiveLanguageTag() {
        return activeLanguageTag;
    }

    public static OcrScript resolveEffectiveScript(Context context) {
        Context resolved = context != null ? context : applicationContext;
        return resolveEffectiveScript(resolved, activeLanguageTag);
    }

    static OcrScript resolveEffectiveScript(Context context, String languageTag) {
        OcrScript configured = GboardOcrSettings.readOfflineScript(context);
        if (configured != OcrScript.AUTO && configured.modelSpec() != null) {
            return configured;
        }
        return OcrScript.resolveFromLanguageTag(languageTag);
    }

    static void updateApplicationContext(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        applicationContext = app != null ? app : context;
    }

    static Context applicationContext() {
        return applicationContext;
    }

    static Context resolveContext(Object peer) {
        Context fromPeer = extractContextFromPeer(peer);
        if (fromPeer != null) {
            if (applicationContext == null) {
                updateApplicationContext(fromPeer);
            }
            return fromPeer;
        }
        return applicationContext;
    }

    static void clearPeerSession(Object peer) {
        if (peer == null) {
            return;
        }
        synchronized (SESSIONS) {
            PeerCaptureSession session = SESSIONS.remove(peer);
            if (session != null) {
                clearSessionLocked(session);
            }
        }
    }

    static void setExecutorsForTesting(Executor background, Executor main) {
        backgroundExecutor = background != null ? background : DEFAULT_BACKGROUND_EXECUTOR;
        mainExecutor = main;
    }

    static void setPpOcrEngineForTesting(PpOcrEngine engine) {
        testPpOcrEngine = engine;
    }

    static void setCachedPpOcrEngineForTesting(PpOcrEngine engine) {
        synchronized (ENGINE_LOCK) {
            cachedPpOcrEngine = engine;
        }
    }

    static Object getLastStockRecognizerForTesting() {
        return lastStockRecognizer;
    }

    static void setCloudClientsForTesting(
            GoogleCloudVisionOcrClient googleClient,
            OpenAiVisionOcrClient openAiClient) {
        googleVisionClient = googleClient != null ? googleClient : new GoogleCloudVisionOcrClient();
        openAiVisionClient = openAiClient != null ? openAiClient : new OpenAiVisionOcrClient();
    }

    static void resetForTesting() {
        synchronized (SESSIONS) {
            for (PeerCaptureSession session : SESSIONS.values()) {
                if (session != null) {
                    clearSessionLocked(session);
                }
            }
            SESSIONS.clear();
        }
        closeCachedPpOcrEngine(false);
        testPpOcrEngine = null;
        googleVisionClient = new GoogleCloudVisionOcrClient();
        openAiVisionClient = new OpenAiVisionOcrClient();
        backgroundExecutor = DEFAULT_BACKGROUND_EXECUTOR;
        mainExecutor = null;
        applicationContext = null;
        activeLanguageTag = null;
        bridge = null;
        lastStockRecognizer = null;
        lastStockProcessMethod = null;
    }

    private static void clearSessionLocked(PeerCaptureSession session) {
        session.generation.incrementAndGet();
        session.frozenBitmap = null;
        session.onSuccessListenerRef = null;
        session.onSuccessListenerClass = null;
        session.lastInputImageRef = null;
        session.inputImageClass = null;
    }

    private static PeerCaptureSession getOrCreateSessionLocked(Object peer) {
        PeerCaptureSession session = SESSIONS.get(peer);
        if (session == null) {
            session = new PeerCaptureSession();
            SESSIONS.put(peer, session);
        }
        return session;
    }

    private static boolean rerunStockRecognizer(
            final Context ctx,
            final PeerCaptureSession session,
            final long expectedGeneration,
            Object inputImage,
            final Object listener) {
        Object stock = lastStockRecognizer;
        Method processMethod = lastStockProcessMethod;
        if (stock == null || processMethod == null || inputImage == null) {
            String message = "Stock ML Kit text recognizer is unavailable on this device";
            GboardOcrUiRuntime.showStatusBanner(message, true);
            notifyToast(ctx, message);
            return false;
        }
        try {
            Object task = processMethod.invoke(stock, inputImage);
            if (task == null) {
                return false;
            }
            Object guardedListener = createGenerationGuardedListener(
                    listener, session, expectedGeneration);
            GboardOcrUiRuntime.hideStatusBanner();
            return attachSuccessListenerToTask(task, guardedListener != null ? guardedListener : listener);
        } catch (Throwable error) {
            String message = sanitizeErrorMessage(ctx, error);
            Log.w(TAG, "Stock ML Kit rerun failed: " + message);
            GboardOcrUiRuntime.showStatusBanner(message, true);
            notifyToast(ctx, message);
            return false;
        }
    }

    private static Object createGenerationGuardedListener(
            final Object delegateListener,
            final PeerCaptureSession session,
            final long expectedGeneration) {
        Class<?>[] interfaces = delegateListener.getClass().getInterfaces();
        if (interfaces.length == 0) {
            return null;
        }
        return Proxy.newProxyInstance(
                delegateListener.getClass().getClassLoader(),
                interfaces,
                new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        if ("equals".equals(method.getName())) {
                            return args != null && args.length == 1 && proxy == args[0];
                        }
                        if ("hashCode".equals(method.getName())) {
                            return System.identityHashCode(proxy);
                        }
                        if ("toString".equals(method.getName())) {
                            return delegateListener.toString();
                        }
                        if (method.getReturnType() == void.class
                                && method.getParameterTypes().length == 1
                                && args != null
                                && args.length == 1) {
                            if (session.generation.get() == expectedGeneration) {
                                invokeSuccessListener(delegateListener, args[0]);
                            }
                            return null;
                        }
                        return null;
                    }
                });
    }

    private static boolean attachSuccessListenerToTask(Object task, Object listener) {
        List<Method> candidates = new ArrayList<Method>();
        for (Method method : task.getClass().getMethods()) {
            if (isCandidateTaskListenerMethod(method, listener)) {
                candidates.add(method);
            }
        }
        for (Class<?> current = task.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (isCandidateTaskListenerMethod(method, listener)
                        && !candidates.contains(method)) {
                    candidates.add(method);
                }
            }
        }

        Method namedFluentInterface = null;
        Method fluentInterface = null;
        Method voidInterface = null;
        Method namedAny = null;
        Method firstFallback = null;
        for (Method method : candidates) {
            String name = method.getName();
            Class<?> paramType = method.getParameterTypes()[0];
            Class<?> returnType = method.getReturnType();
            boolean isInterfaceParam = paramType.isInterface();
            boolean isNamed = "addOnSuccessListener".equals(name);
            if (isNamed && isInterfaceParam) {
                namedFluentInterface = method;
                break;
            }
            if (isInterfaceParam && returnType != void.class && fluentInterface == null) {
                fluentInterface = method;
            } else if (isInterfaceParam && returnType == void.class && voidInterface == null) {
                voidInterface = method;
            } else if (isNamed && namedAny == null) {
                namedAny = method;
            } else if (firstFallback == null) {
                firstFallback = method;
            }
        }

        Method best = namedFluentInterface != null
                ? namedFluentInterface
                : fluentInterface != null
                        ? fluentInterface
                        : voidInterface != null
                                ? voidInterface
                                : namedAny != null
                                        ? namedAny
                                        : firstFallback;
        if (best == null) {
            return false;
        }
        try {
            best.setAccessible(true);
            best.invoke(task, listener);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isCandidateTaskListenerMethod(Method method, Object listener) {
        if (Modifier.isStatic(method.getModifiers())
                || method.getDeclaringClass() == Object.class
                || method.getName().startsWith("remove")) {
            return false;
        }
        Class<?>[] params = method.getParameterTypes();
        if (params.length != 1) {
            return false;
        }
        Class<?> paramType = params[0];
        if (paramType == Object.class || paramType.isPrimitive() || !paramType.isInstance(listener)) {
            return false;
        }
        Class<?> returnType = method.getReturnType();
        return returnType == void.class || !returnType.isPrimitive();
    }

    private static Object resolveOrRebuildSuccessListenerLocked(
            Object peer,
            PeerCaptureSession session) {
        Object existing = session.onSuccessListenerRef != null
                ? session.onSuccessListenerRef.get()
                : null;
        if (existing != null) {
            return existing;
        }
        Object rebuilt = rebuildSuccessListener(peer, session.onSuccessListenerClass);
        if (rebuilt != null) {
            session.onSuccessListenerRef = new WeakReference<Object>(rebuilt);
        }
        return rebuilt;
    }

    private static Object rebuildSuccessListener(Object peer, Class<?> listenerClass) {
        if (peer == null || listenerClass == null) {
            return null;
        }
        Constructor<?> exactCtor = null;
        Constructor<?> assignableCtor = null;
        Constructor<?> noArgCtor = null;
        for (Constructor<?> ctor : listenerClass.getDeclaredConstructors()) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length == 1 && params[0] != Object.class) {
                if (params[0] == peer.getClass()) {
                    exactCtor = ctor;
                    break;
                }
                if (params[0].isAssignableFrom(peer.getClass()) && assignableCtor == null) {
                    assignableCtor = ctor;
                }
            } else if (params.length == 0 && noArgCtor == null) {
                noArgCtor = ctor;
            }
        }
        Constructor<?> selected = exactCtor != null ? exactCtor : assignableCtor;
        if (selected != null) {
            try {
                selected.setAccessible(true);
                return selected.newInstance(peer);
            } catch (Throwable ignored) {
            }
        }
        if (noArgCtor != null) {
            try {
                noArgCtor.setAccessible(true);
                return noArgCtor.newInstance();
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object rebuildInputImage(Class<?> inputImageClass, Bitmap frozenBitmap) {
        if (inputImageClass == null || frozenBitmap == null || frozenBitmap.isRecycled()) {
            return null;
        }
        Bitmap bitmapArg = safeCopyBitmap(frozenBitmap);
        if (bitmapArg == null) {
            bitmapArg = frozenBitmap;
        }
        boolean copied = bitmapArg != frozenBitmap;
        Constructor<?> bitmapOnlyCtor = null;
        Constructor<?> bitmapRotationCtor = null;
        for (Constructor<?> ctor : inputImageClass.getDeclaredConstructors()) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length == 1 && params[0] == Bitmap.class) {
                bitmapOnlyCtor = ctor;
                break;
            }
            if (params.length == 2 && params[0] == Bitmap.class && params[1] == int.class) {
                bitmapRotationCtor = ctor;
            }
        }
        if (bitmapOnlyCtor != null) {
            try {
                bitmapOnlyCtor.setAccessible(true);
                return bitmapOnlyCtor.newInstance(bitmapArg);
            } catch (Throwable ignored) {
            }
        }
        if (bitmapRotationCtor != null) {
            try {
                bitmapRotationCtor.setAccessible(true);
                return bitmapRotationCtor.newInstance(bitmapArg, Integer.valueOf(0));
            } catch (Throwable ignored) {
            }
        }
        for (Method method : inputImageClass.getDeclaredMethods()) {
            if (!Modifier.isStatic(method.getModifiers())
                    || !inputImageClass.isAssignableFrom(method.getReturnType())) {
                continue;
            }
            Class<?>[] params = method.getParameterTypes();
            try {
                if (params.length == 1 && params[0] == Bitmap.class) {
                    method.setAccessible(true);
                    return method.invoke(null, bitmapArg);
                }
                if (params.length == 2 && params[0] == Bitmap.class && params[1] == int.class) {
                    method.setAccessible(true);
                    return method.invoke(null, bitmapArg, Integer.valueOf(0));
                }
            } catch (Throwable ignored) {
            }
        }
        if (copied) {
            recycleQuietly(bitmapArg);
        }
        return null;
    }

    private static Method resolveProcessMethod(Class<?> recognizerInterface) {
        if (recognizerInterface == null) {
            return null;
        }
        for (Method method : recognizerInterface.getMethods()) {
            if (isRecognizerProcessMethod(method)) {
                return method;
            }
        }
        for (Method method : recognizerInterface.getDeclaredMethods()) {
            if (isRecognizerProcessMethod(method)) {
                return method;
            }
        }
        return null;
    }

    private static boolean isRecognizerProcessMethod(Method method) {
        Class<?>[] params = method.getParameterTypes();
        return method.getDeclaringClass() != Object.class
                && params.length == 1
                && method.getReturnType() != void.class
                && !params[0].isPrimitive()
                && params[0] != Object.class
                && !"equals".equals(method.getName());
    }

    private static OcrResult.OcrDocument recognizeBitmap(
            Context ctx,
            Bitmap bitmap,
            OcrMode mode,
            String languageSnapshot) throws Exception {
        if (mode == OcrMode.CLOUD_GOOGLE_VISION) {
            String apiKey = GboardOcrSettings.readGoogleVisionApiKey(ctx);
            OcrImageEncoder.EncodedImage encoded = OcrImageEncoder.encodeBitmap(bitmap);
            return googleVisionClient.recognize(encoded, apiKey);
        }
        if (mode == OcrMode.CLOUD_OPENAI) {
            String baseUrl = GboardOcrSettings.readOpenAiBaseUrl(ctx);
            String apiKey = GboardOcrSettings.readOpenAiApiKey(ctx);
            String model = GboardOcrSettings.readOpenAiModel(ctx);
            OcrImageEncoder.EncodedImage encoded = OcrImageEncoder.encodeBitmap(bitmap);
            return openAiVisionClient.recognize(encoded, baseUrl, apiKey, model);
        }

        OcrScript script = resolveEffectiveScript(ctx, languageSnapshot);
        PpOcrEngine engine = getOrCreatePpOcrEngine(ctx);
        GboardOcrModelManager.ProgressCallback progressCallback =
                new GboardOcrModelManager.ProgressCallback() {
                    @Override
                    public void onProgress(String modelKey, int percent) {
                        GboardOcrUiRuntime.showStatusBanner(
                                "Downloading " + modelKey + ": " + percent + "%",
                                false);
                    }
                };
        if (testPpOcrEngine == null && ctx != null) {
            GboardOcrModelManager modelManager = GboardOcrModelManager.getInstance(ctx);
            if (!modelManager.isScriptReady(script)) {
                String msg = "Downloading " + script.shortLabel() + " OCR model...";
                GboardOcrUiRuntime.showStatusBanner(msg, false);
                notifyToast(ctx, msg);
            }
        }

        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        long pixelCount = (long) width * (long) height;
        if (pixelCount <= 0 || pixelCount > Integer.MAX_VALUE) {
            throw new OcrException("Invalid bitmap dimensions for OCR");
        }
        int[] argbPixels = new int[(int) pixelCount];
        bitmap.getPixels(argbPixels, 0, width, 0, 0, width, height);
        return engine.recognize(argbPixels, width, height, script, progressCallback);
    }

    private static PpOcrEngine getOrCreatePpOcrEngine(Context ctx) throws OcrException {
        PpOcrEngine injected = testPpOcrEngine;
        if (injected != null) {
            return injected;
        }
        synchronized (ENGINE_LOCK) {
            if (cachedPpOcrEngine != null) {
                return cachedPpOcrEngine;
            }
            if (ctx == null) {
                throw new OcrException("Application context is unavailable for offline OCR");
            }
            GboardOcrModelManager modelManager = GboardOcrModelManager.getInstance(ctx);
            cachedPpOcrEngine = new PpOcrEngine(modelManager);
            return cachedPpOcrEngine;
        }
    }

    private static void closeCachedPpOcrEngine(boolean async) {
        final PpOcrEngine engineToClose;
        synchronized (ENGINE_LOCK) {
            engineToClose = cachedPpOcrEngine;
            cachedPpOcrEngine = null;
        }
        if (engineToClose == null) {
            return;
        }
        Runnable closeTask = new Runnable() {
            @Override
            public void run() {
                try {
                    engineToClose.close();
                } catch (Throwable ignored) {
                }
            }
        };
        if (async) {
            backgroundExecutor.execute(closeTask);
        } else {
            closeTask.run();
        }
    }

    private static final class RecognizerInvocationHandler implements InvocationHandler {
        private final Object stockRecognizer;

        RecognizerInvocationHandler(Object stockRecognizer) {
            this.stockRecognizer = stockRecognizer;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            Class<?>[] params = method.getParameterTypes();

            if (method.getDeclaringClass() == Object.class) {
                if ("equals".equals(name) && params.length == 1) {
                    return args != null && args.length == 1 && proxy == args[0];
                }
                if ("hashCode".equals(name) && params.length == 0) {
                    return System.identityHashCode(proxy);
                }
                if ("toString".equals(name) && params.length == 0) {
                    return "PixelBoardOcrRecognizerProxy@"
                            + Integer.toHexString(System.identityHashCode(proxy));
                }
            }

            if ("close".equals(name) && params.length == 0 && method.getReturnType() == void.class) {
                closeCachedPpOcrEngine(true);
                if (stockRecognizer != null) {
                    if (lastStockRecognizer == stockRecognizer) {
                        lastStockRecognizer = null;
                    }
                    invokeQuietly(method, stockRecognizer, args);
                }
                return null;
            }

            if (isRecognizerProcessMethod(method)) {
                lastStockProcessMethod = method;
                Object inputImage = (args != null && args.length > 0) ? args[0] : null;
                return handleProcess(method, args, inputImage);
            }

            if (stockRecognizer != null) {
                return invokeUnwrapped(method, stockRecognizer, args);
            }
            return defaultReturnValue(method.getReturnType());
        }

        private Object handleProcess(Method method, Object[] args, Object inputImage)
                throws Throwable {
            final Context ctx = applicationContext;
            final OcrMode mode = GboardOcrSettings.readMode(ctx);
            if (mode == OcrMode.STOCK_MLKIT) {
                if (stockRecognizer != null) {
                    return invokeUnwrapped(method, stockRecognizer, args);
                }
                GboardOcrBridge activeBridge = bridge;
                if (activeBridge == null) {
                    throw new IllegalStateException(
                            "Stock ML Kit text recognizer is unavailable on this device");
                }
                Object failedTask = activeBridge.newTask();
                activeBridge.failTask(
                        failedTask,
                        new OcrException(
                                "Stock ML Kit text recognizer is unavailable on this device"));
                return failedTask;
            }

            final GboardOcrBridge activeBridge = bridge;
            if (activeBridge == null) {
                throw new IllegalStateException("OCR bridge types are not registered");
            }
            final Object task = activeBridge.newTask();
            final Bitmap bitmapSnapshot = safeCopyBitmap(extractBitmap(inputImage));
            if (bitmapSnapshot == null) {
                activeBridge.failTask(
                        task,
                        new OcrException("InputImage does not contain a valid Bitmap"));
                return task;
            }

            final String languageSnapshot = activeLanguageTag;
            final OcrScript plannedScript = resolveEffectiveScript(ctx, languageSnapshot);
            Log.i(TAG, "Running OCR process mode=" + mode.wireValue()
                    + " script=" + plannedScript.wireValue()
                    + " langTag=" + languageSnapshot);
            backgroundExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        OcrResult.OcrDocument doc =
                                recognizeBitmap(ctx, bitmapSnapshot, mode, languageSnapshot);
                        final int blockCount = doc != null && doc.blocks != null
                                ? doc.blocks.size()
                                : 0;
                        Log.i(TAG, "OCR process succeeded: mode=" + mode.wireValue()
                                + " blocks=" + blockCount);
                        GboardOcrUiRuntime.hideStatusBanner();
                        final Object gboardText = activeBridge.toGboardText(doc);
                        dispatchToMainThread(new Runnable() {
                            @Override
                            public void run() {
                                activeBridge.completeTask(task, gboardText);
                            }
                        });
                    } catch (final Exception error) {
                        final String message = sanitizeErrorMessage(ctx, error);
                        Log.w(TAG, "OCR processing failed: " + message);
                        GboardOcrUiRuntime.showStatusBanner(message, true);
                        dispatchToMainThread(new Runnable() {
                            @Override
                            public void run() {
                                activeBridge.failTask(task, new OcrException(message, error));
                            }
                        });
                        notifyToast(ctx, message);
                    } catch (final Throwable fatal) {
                        final String message = sanitizeErrorMessage(ctx, fatal);
                        Log.w(TAG, "OCR processing error: " + message);
                        GboardOcrUiRuntime.showStatusBanner(message, true);
                        dispatchToMainThread(new Runnable() {
                            @Override
                            public void run() {
                                activeBridge.failTask(task, new OcrException(message, fatal));
                            }
                        });
                    } finally {
                        recycleQuietly(bitmapSnapshot);
                    }
                }
            });
            return task;
        }
    }

    private static final class PeerCaptureSession {
        final AtomicLong generation = new AtomicLong(0L);
        Bitmap frozenBitmap;
        WeakReference<Object> onSuccessListenerRef;
        Class<?> onSuccessListenerClass;
        WeakReference<Object> lastInputImageRef;
        Class<?> inputImageClass;
    }

    static String extractLanguageTagFromPeer(Object peer) {
        if (peer == null) {
            return null;
        }
        for (Class<?> current = peer.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                Class<?> fieldType = field.getType();
                if (isSkippablePeerFieldType(fieldType)) {
                    continue;
                }
                field.setAccessible(true);
                Object candidate;
                try {
                    candidate = field.get(peer);
                } catch (Throwable ignored) {
                    continue;
                }
                if (candidate == null) {
                    continue;
                }
                if (isImeDefType(candidate.getClass())) {
                    String tag = extractLanguageTagFromImeDef(candidate);
                    if (tag != null) {
                        return tag;
                    }
                    continue;
                }
                if (isInputMethodEntryType(candidate.getClass())) {
                    String tag = extractLanguageTagFromEntry(candidate);
                    if (tag != null) {
                        return tag;
                    }
                    continue;
                }
                Method entryGetter = findEntryZeroArgMethod(candidate.getClass());
                if (entryGetter != null) {
                    try {
                        entryGetter.setAccessible(true);
                        Object entry = entryGetter.invoke(candidate);
                        String tag = extractLanguageTagFromEntry(entry);
                        if (tag != null) {
                            return tag;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return null;
    }

    private static boolean isSkippablePeerFieldType(Class<?> type) {
        if (type == null || type.isPrimitive() || type.isArray()) {
            return true;
        }
        if (type == String.class
                || View.class.isAssignableFrom(type)
                || Context.class.isAssignableFrom(type)
                || Bitmap.class.isAssignableFrom(type)
                || Collection.class.isAssignableFrom(type)
                || Map.class.isAssignableFrom(type)) {
            return true;
        }
        String name = type.getName();
        return name.startsWith("java.")
                || name.startsWith("javax.")
                || name.startsWith("android.");
    }

    private static boolean isImeDefType(Class<?> type) {
        return type != null && type.getName().endsWith("ImeDef");
    }

    private static boolean isInputMethodEntryType(Class<?> type) {
        if (isSkippablePeerFieldType(type) || type == Object.class || isImeDefType(type)) {
            return false;
        }
        for (Method method : collectZeroArgMethods(type)) {
            Class<?> ret = method.getReturnType();
            if (isImeDefType(ret) || InputMethodSubtype.class.isAssignableFrom(ret)) {
                return true;
            }
        }
        return false;
    }

    private static Method findEntryZeroArgMethod(Class<?> delegateClass) {
        if (delegateClass == null) {
            return null;
        }
        for (Method method : collectZeroArgMethods(delegateClass)) {
            if (isInputMethodEntryType(method.getReturnType())) {
                return method;
            }
        }
        return null;
    }

    private static String extractLanguageTagFromEntry(Object entry) {
        if (entry == null) {
            return null;
        }
        List<Method> methods = collectZeroArgMethods(entry.getClass());
        for (Method method : methods) {
            if (isImeDefType(method.getReturnType())) {
                try {
                    method.setAccessible(true);
                    Object imeDef = method.invoke(entry);
                    String tag = extractLanguageTagFromImeDef(imeDef);
                    if (tag != null) {
                        return tag;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        for (Method method : methods) {
            if (InputMethodSubtype.class.isAssignableFrom(method.getReturnType())) {
                try {
                    method.setAccessible(true);
                    Object subtypeObj = method.invoke(entry);
                    if (subtypeObj instanceof InputMethodSubtype) {
                        String tag = extractLanguageTagFromSubtype((InputMethodSubtype) subtypeObj);
                        if (tag != null) {
                            return tag;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        for (Method method : methods) {
            Class<?> ret = method.getReturnType();
            if (Parcelable.class.isAssignableFrom(ret) || isLanguageTagOrLocaleType(ret)) {
                try {
                    method.setAccessible(true);
                    Object value = method.invoke(entry);
                    String tag = readLanguageTagObject(ret, value);
                    if (tag != null) {
                        return tag;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static List<Method> collectZeroArgMethods(Class<?> targetClass) {
        List<Method> result = new ArrayList<Method>();
        if (targetClass == null) {
            return result;
        }
        for (Method method : targetClass.getMethods()) {
            if (!Modifier.isStatic(method.getModifiers())
                    && method.getDeclaringClass() != Object.class
                    && method.getParameterTypes().length == 0
                    && method.getReturnType() != void.class) {
                result.add(method);
            }
        }
        for (Class<?> current = targetClass;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (!Modifier.isStatic(method.getModifiers())
                        && method.getParameterTypes().length == 0
                        && method.getReturnType() != void.class
                        && !result.contains(method)) {
                    result.add(method);
                }
            }
        }
        result.sort(new Comparator<Method>() {
            @Override
            public int compare(Method a, Method b) {
                return a.getName().compareTo(b.getName());
            }
        });
        return result;
    }

    private static String extractLanguageTagFromSubtype(InputMethodSubtype subtype) {
        if (subtype == null) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                String tag = subtype.getLanguageTag();
                if (isPlausibleLanguageTag(tag)) {
                    return tag.trim();
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            String localeStr = subtype.getLocale();
            if (isPlausibleLanguageTag(localeStr)) {
                return localeStr.trim();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    static String extractLanguageTagFromImeDef(Object imeDef) {
        if (imeDef == null) {
            return null;
        }
        for (Class<?> current = imeDef.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())
                        || !isLanguageTagOrLocaleType(field.getType())) {
                    continue;
                }
                field.setAccessible(true);
                try {
                    Object value = field.get(imeDef);
                    String extracted = readLanguageTagObject(field.getType(), value);
                    if (extracted != null) {
                        return extracted;
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        String[] candidateFields = new String[] { "f", "A" };
        for (String fieldName : candidateFields) {
            Field field = findField(imeDef.getClass(), fieldName);
            if (field == null || Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            try {
                Object value = field.get(imeDef);
                if (value != null
                        && (isLanguageTagOrLocaleType(field.getType())
                                || isObfuscatedLanguageTagObject(value))) {
                    String extracted = readLanguageTagObject(field.getType(), value);
                    if (extracted != null) {
                        return extracted;
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        for (Class<?> current = imeDef.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                field.setAccessible(true);
                try {
                    Object value = field.get(imeDef);
                    if (value != null && isObfuscatedLanguageTagObject(value)) {
                        String extracted = readLanguageTagObject(field.getType(), value);
                        if (extracted != null) {
                            return extracted;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        if (isImeDefType(imeDef.getClass())) {
            Field languageField = findField(imeDef.getClass(), "e");
            if (languageField != null
                    && !Modifier.isStatic(languageField.getModifiers())
                    && languageField.getType() == String.class) {
                try {
                    Object raw = languageField.get(imeDef);
                    if (raw instanceof String && isPlausibleLanguageTag((String) raw)) {
                        return ((String) raw).trim();
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static String readLanguageTagObject(Class<?> declaredType, Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Locale) {
            String tag = ((Locale) value).toLanguageTag();
            return isPlausibleLanguageTag(tag) ? tag.trim() : null;
        }
        if (!isLanguageTagType(declaredType) && !isObfuscatedLanguageTagObject(value)) {
            return null;
        }
        String fromFields = extractPlausibleTagFromLanguageTagFields(value);
        if (fromFields != null) {
            return fromFields;
        }
        return extractLocaleFieldTag(value);
    }

    private static boolean isObfuscatedLanguageTagObject(Object value) {
        if (value == null) {
            return false;
        }
        if (isLanguageTagType(value.getClass())) {
            return true;
        }
        if (!(value instanceof Parcelable)) {
            return false;
        }
        return hasLocaleField(value.getClass())
                && (extractPlausibleTagFromLanguageTagFields(value) != null
                        || extractLocaleFieldTag(value) != null);
    }

    private static boolean hasLocaleField(Class<?> type) {
        for (Class<?> current = type;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())
                        && Locale.class.isAssignableFrom(field.getType())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String extractPlausibleTagFromLanguageTagFields(Object value) {
        Field nField = findField(value.getClass(), "n");
        if (nField != null
                && !Modifier.isStatic(nField.getModifiers())
                && nField.getType() == String.class) {
            try {
                Object raw = nField.get(value);
                if (raw instanceof String && isPlausibleLanguageTag((String) raw)) {
                    return ((String) raw).trim();
                }
            } catch (Throwable ignored) {
            }
        }
        String str = value.toString();
        if (isPlausibleLanguageTag(str)) {
            return str.trim();
        }
        return null;
    }

    private static String extractLocaleFieldTag(Object value) {
        for (Class<?> current = value.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())
                        || !Locale.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                field.setAccessible(true);
                try {
                    Object loc = field.get(value);
                    if (loc instanceof Locale) {
                        String tag = ((Locale) loc).toLanguageTag();
                        if (isPlausibleLanguageTag(tag)) {
                            return tag.trim();
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    static boolean isPlausibleLanguageTag(String raw) {
        if (!isNonBlank(raw)) {
            return false;
        }
        String trimmed = raw.trim();
        if (trimmed.indexOf('@') >= 0 || trimmed.indexOf('/') >= 0) {
            return false;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if ("und".equals(lower)
                || "zz".equals(lower)
                || "zxx".equals(lower)
                || "mul".equals(lower)
                || "root".equals(lower)
                || lower.endsWith("-zz")
                || lower.endsWith("_zz")) {
            return false;
        }
        return BCP47_TAG_PATTERN.matcher(trimmed).matches();
    }

    private static boolean isLanguageTagOrLocaleType(Class<?> type) {
        return isLanguageTagType(type)
                || (type != null && Locale.class.isAssignableFrom(type));
    }

    private static boolean isLanguageTagType(Class<?> type) {
        return type != null && type.getName().endsWith("LanguageTag");
    }

    static Bitmap extractBitmap(Object inputImage) {
        if (inputImage == null) {
            return null;
        }
        if (inputImage instanceof Bitmap) {
            Bitmap direct = (Bitmap) inputImage;
            return direct.isRecycled() ? null : direct;
        }
        for (Class<?> current = inputImage.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                if (Bitmap.class.isAssignableFrom(field.getType())) {
                    try {
                        field.setAccessible(true);
                        Object value = field.get(inputImage);
                        if (value instanceof Bitmap && !((Bitmap) value).isRecycled()) {
                            return (Bitmap) value;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        for (Class<?> current = inputImage.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (Modifier.isStatic(method.getModifiers())) {
                    continue;
                }
                if (method.getParameterTypes().length == 0
                        && Bitmap.class.isAssignableFrom(method.getReturnType())) {
                    try {
                        method.setAccessible(true);
                        Object value = method.invoke(inputImage);
                        if (value instanceof Bitmap && !((Bitmap) value).isRecycled()) {
                            return (Bitmap) value;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return null;
    }

    static Bitmap safeCopyBitmap(Bitmap source) {
        if (source == null || source.isRecycled()) {
            return null;
        }
        int width = source.getWidth();
        int height = source.getHeight();
        if (width <= 0 || height <= 0) {
            return null;
        }
        try {
            Bitmap copied = source.copy(Bitmap.Config.ARGB_8888, false);
            if (copied != null && !copied.isRecycled()) {
                return copied;
            }
        } catch (Throwable ignored) {
        }
        try {
            Bitmap fallback = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(fallback);
            canvas.drawBitmap(source, 0f, 0f, null);
            return fallback;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static boolean invokeSuccessListener(Object listener, Object result) {
        if (listener == null || result == null) {
            return false;
        }
        Method best = resolveSuccessListenerMethod(listener.getClass(), result);
        if (best == null) {
            return false;
        }
        try {
            best.setAccessible(true);
            best.invoke(listener, result);
            return true;
        } catch (Throwable error) {
            Log.w(TAG, "Failed to invoke OCR OnSuccessListener", error);
            return false;
        }
    }

    private static Method resolveSuccessListenerMethod(Class<?> listenerClass, Object result) {
        List<Method> allCandidates = new ArrayList<Method>();
        for (Method m : listenerClass.getMethods()) {
            if (isCandidateListenerMethod(m, result)) {
                allCandidates.add(m);
            }
        }
        for (Class<?> current = listenerClass;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Method m : current.getDeclaredMethods()) {
                if (isCandidateListenerMethod(m, result) && !allCandidates.contains(m)) {
                    allCandidates.add(m);
                }
            }
        }
        for (Class<?> iface : listenerClass.getInterfaces()) {
            for (Method m : iface.getMethods()) {
                if (isCandidateListenerMethod(m, result) && !allCandidates.contains(m)) {
                    allCandidates.add(m);
                }
            }
        }

        Method namedOnSuccess = null;
        Method namedE = null;
        Method objectParam = null;
        Method firstFallback = null;
        for (Method m : allCandidates) {
            String name = m.getName();
            Class<?> param = m.getParameterTypes()[0];
            if ("onSuccess".equals(name)) {
                if (param == Object.class || namedOnSuccess == null) {
                    namedOnSuccess = m;
                }
            } else if ("e".equals(name)) {
                if (param == Object.class || namedE == null) {
                    namedE = m;
                }
            } else if (param == Object.class && objectParam == null) {
                objectParam = m;
            } else if (firstFallback == null) {
                firstFallback = m;
            }
        }
        if (namedOnSuccess != null) {
            return namedOnSuccess;
        }
        if (namedE != null) {
            return namedE;
        }
        if (objectParam != null) {
            return objectParam;
        }
        return firstFallback;
    }

    private static boolean isCandidateListenerMethod(Method method, Object result) {
        if (Modifier.isStatic(method.getModifiers())
                || method.getReturnType() != void.class
                || method.getDeclaringClass() == Object.class) {
            return false;
        }
        Class<?>[] params = method.getParameterTypes();
        if (params.length != 1) {
            return false;
        }
        return params[0] == Object.class || params[0].isInstance(result);
    }

    private static Class<?> resolveRecognizerInterface(Object stockOptional) {
        Object stockRecognizer = unwrapOptional(stockOptional);
        if (stockRecognizer != null) {
            Class<?> fromInterfaces = findTextRecognizerInterface(stockRecognizer.getClass());
            if (fromInterfaces != null) {
                return fromInterfaces;
            }
        }

        List<ClassLoader> loaders = new ArrayList<ClassLoader>(5);
        if (stockRecognizer != null) {
            loaders.add(stockRecognizer.getClass().getClassLoader());
        }
        if (stockOptional != null) {
            loaders.add(stockOptional.getClass().getClassLoader());
        }
        GboardOcrBridge activeBridge = bridge;
        if (activeBridge != null) {
            loaders.add(activeBridge.taskImplClass().getClassLoader());
        }
        loaders.add(Thread.currentThread().getContextClassLoader());
        loaders.add(GboardOcrRuntime.class.getClassLoader());

        return tryLoadClass(TEXT_RECOGNIZER_CLASS, loaders);
    }

    private static Class<?> findTextRecognizerInterface(Class<?> clazz) {
        for (Class<?> current = clazz;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Class<?> iface : current.getInterfaces()) {
                if (TEXT_RECOGNIZER_CLASS.equals(iface.getName())) {
                    return iface;
                }
                Class<?> nested = findTextRecognizerInterface(iface);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private static Object unwrapOptional(Object optional) {
        if (optional == null) {
            return null;
        }
        if (optional instanceof Optional<?>) {
            Optional<?> javaOpt = (Optional<?>) optional;
            return javaOpt.isPresent() ? javaOpt.get() : null;
        }
        try {
            Method isPresent = optional.getClass().getMethod("isPresent");
            Object present = isPresent.invoke(optional);
            if (Boolean.TRUE.equals(present)) {
                Method get = optional.getClass().getMethod("get");
                return get.invoke(optional);
            }
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object wrapInOptional(
            Object templateOptional,
            Object proxy,
            ClassLoader preferredLoader) {
        if (templateOptional != null) {
            try {
                Method ofMethod = templateOptional.getClass().getMethod("of", Object.class);
                return ofMethod.invoke(null, proxy);
            } catch (Throwable ignored) {
            }
        }

        List<ClassLoader> loaders = new ArrayList<ClassLoader>(3);
        loaders.add(preferredLoader);
        loaders.add(Thread.currentThread().getContextClassLoader());
        loaders.add(GboardOcrRuntime.class.getClassLoader());

        Class<?> desugaredOptional = tryLoadClass(DESUGARED_OPTIONAL_CLASS, loaders);
        if (desugaredOptional != null) {
            try {
                Method ofMethod = desugaredOptional.getMethod("of", Object.class);
                return ofMethod.invoke(null, proxy);
            } catch (Throwable ignored) {
            }
        }
        return Optional.of(proxy);
    }

    private static Class<?> tryLoadClass(String className, List<ClassLoader> loaders) {
        for (ClassLoader loader : loaders) {
            if (loader == null) {
                continue;
            }
            try {
                return Class.forName(className, false, loader);
            } catch (ClassNotFoundException ignored) {
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    static Context extractContextFromPeer(Object peer) {
        if (peer == null) {
            return null;
        }
        for (Class<?> current = peer.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                if (Context.class.isAssignableFrom(field.getType())) {
                    try {
                        field.setAccessible(true);
                        Object value = field.get(peer);
                        if (value instanceof Context) {
                            return (Context) value;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        for (Class<?> current = peer.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                if (View.class.isAssignableFrom(field.getType())) {
                    try {
                        field.setAccessible(true);
                        Object value = field.get(peer);
                        if (value instanceof View && ((View) value).getContext() != null) {
                            return ((View) value).getContext();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return null;
    }

    private static void dispatchToMainThread(Runnable runnable) {
        Executor override = mainExecutor;
        if (override != null) {
            override.execute(runnable);
            return;
        }
        try {
            Looper looper = Looper.getMainLooper();
            if (looper != null) {
                if (looper == Looper.myLooper()) {
                    runnable.run();
                } else {
                    new Handler(looper).post(runnable);
                }
                return;
            }
        } catch (Throwable ignored) {
        }
        runnable.run();
    }

    private static void notifyToast(final Context ctx, final String message) {
        if (ctx == null || !isNonBlank(message)) {
            return;
        }
        dispatchToMainThread(new Runnable() {
            @Override
            public void run() {
                try {
                    Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static String sanitizeErrorMessage(Context ctx, Throwable error) {
        String raw = error != null ? error.getMessage() : null;
        if (!isNonBlank(raw)) {
            return error != null ? error.getClass().getSimpleName() : "OCR failed";
        }
        String sanitized = raw;
        if (ctx != null) {
            sanitized = OcrHttpClient.redactSecret(
                    sanitized, GboardOcrSettings.readGoogleVisionApiKey(ctx));
            sanitized = OcrHttpClient.redactSecret(
                    sanitized, GboardOcrSettings.readOpenAiApiKey(ctx));
        }
        return sanitized;
    }

    private static Object invokeUnwrapped(Method method, Object target, Object[] args)
            throws Throwable {
        try {
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            throw cause != null ? cause : e;
        }
    }

    private static void invokeQuietly(Method method, Object target, Object[] args) {
        try {
            method.setAccessible(true);
            method.invoke(target, args);
        } catch (Throwable ignored) {
        }
    }

    private static Object defaultReturnValue(Class<?> returnType) {
        if (returnType == boolean.class) {
            return Boolean.FALSE;
        }
        if (returnType == int.class) {
            return Integer.valueOf(0);
        }
        if (returnType == long.class) {
            return Long.valueOf(0L);
        }
        if (returnType == float.class) {
            return Float.valueOf(0.0f);
        }
        if (returnType == double.class) {
            return Double.valueOf(0.0d);
        }
        if (returnType == short.class) {
            return Short.valueOf((short) 0);
        }
        if (returnType == byte.class) {
            return Byte.valueOf((byte) 0);
        }
        if (returnType == char.class) {
            return Character.valueOf('\0');
        }
        return null;
    }

    private static Field findField(Class<?> clazz, String name) {
        for (Class<?> current = clazz;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    private static void recycleQuietly(Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            try {
                bitmap.recycle();
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean isNonBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
