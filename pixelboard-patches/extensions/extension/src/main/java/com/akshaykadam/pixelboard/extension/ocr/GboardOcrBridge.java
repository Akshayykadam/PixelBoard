package com.akshaykadam.pixelboard.extension.ocr;

import android.graphics.Point;
import android.graphics.Rect;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Converts normalized {@link OcrResult.OcrDocument} hierarchies into Gboard's obfuscated ML Kit
 * {@code Text}, {@code TextBlock}, {@code Line}, {@code Element}, and {@code TaskImpl} types.
 */
public final class GboardOcrBridge {
    private final Class<?> taskImplClass;
    private final Constructor<?> taskImplCtor;
    private final Method setResultMethod;
    private final Method setExceptionMethod;
    private final Constructor<?> textCtor;
    private final Constructor<?> blockCtor;
    private final Constructor<?> lineCtor;
    private final Constructor<?> elementCtor;

    private GboardOcrBridge(
            Class<?> taskImplClass,
            Constructor<?> taskImplCtor,
            Method setResultMethod,
            Method setExceptionMethod,
            Constructor<?> textCtor,
            Constructor<?> blockCtor,
            Constructor<?> lineCtor,
            Constructor<?> elementCtor) {
        this.taskImplClass = taskImplClass;
        this.taskImplCtor = taskImplCtor;
        this.setResultMethod = setResultMethod;
        this.setExceptionMethod = setExceptionMethod;
        this.textCtor = textCtor;
        this.blockCtor = blockCtor;
        this.lineCtor = lineCtor;
        this.elementCtor = elementCtor;
    }

    public static GboardOcrBridge create(
            Class<?> taskImplClass,
            Class<?> textClass,
            Class<?> blockClass,
            Class<?> lineClass,
            Class<?> elementClass) {
        if (taskImplClass == null
                || textClass == null
                || blockClass == null
                || lineClass == null
                || elementClass == null) {
            throw new IllegalArgumentException("All OCR bridge classes must be non-null");
        }

        Constructor<?> taskImplCtor = findNoArgConstructor(taskImplClass);
        Method setResult = findSetResultMethod(taskImplClass);
        Method setException = findSetExceptionMethod(taskImplClass);

        Constructor<?> textCtor = findConstructor(textClass, List.class);
        Constructor<?> blockCtor = findConstructor(
                blockClass, String.class, Rect.class, List.class, String.class, List.class);
        Constructor<?> lineCtor = findConstructor(
                lineClass, String.class, Rect.class, List.class, String.class, List.class, float.class);
        Constructor<?> elementCtor = findConstructor(
                elementClass, String.class, Rect.class, List.class, String.class);

        return new GboardOcrBridge(
                taskImplClass,
                taskImplCtor,
                setResult,
                setException,
                textCtor,
                blockCtor,
                lineCtor,
                elementCtor);
    }

    Class<?> taskImplClass() {
        return taskImplClass;
    }

    public Object newTask() {
        return invokeConstructor(taskImplCtor);
    }

    public void completeTask(Object task, Object result) {
        if (task == null) {
            throw new IllegalArgumentException("task must not be null");
        }
        invokeMethod(setResultMethod, task, result);
    }

    public void failTask(Object task, Exception error) {
        if (task == null) {
            throw new IllegalArgumentException("task must not be null");
        }
        Exception effectiveError = error != null ? error : new OcrException("OCR execution failed");
        invokeMethod(setExceptionMethod, task, effectiveError);
    }

    public Object toGboardText(OcrResult.OcrDocument document) {
        if (document == null || document.isEmpty()) {
            return invokeConstructor(textCtor, Collections.emptyList());
        }

        List<Object> blockObjects = new ArrayList<Object>(document.blocks.size());
        for (OcrResult.OcrBlock block : document.blocks) {
            Object gboardBlock = convertBlock(block);
            if (gboardBlock != null) {
                blockObjects.add(gboardBlock);
            }
        }
        return invokeConstructor(textCtor, blockObjects);
    }

    private Object convertBlock(OcrResult.OcrBlock block) {
        if (block == null || block.bounds == null || block.lines == null || block.lines.isEmpty()) {
            return null;
        }

        List<Object> lineObjects = new ArrayList<Object>(block.lines.size());
        StringBuilder joinedLines = new StringBuilder();
        for (OcrResult.OcrLine line : block.lines) {
            ConvertedLine convertedLine = convertLine(line);
            if (convertedLine != null) {
                lineObjects.add(convertedLine.gboardLine);
                if (joinedLines.length() > 0) {
                    joinedLines.append('\n');
                }
                joinedLines.append(convertedLine.text);
            }
        }
        if (lineObjects.isEmpty()) {
            return null;
        }

        String blockText = nonNull(block.text).trim();
        if (blockText.isEmpty()) {
            blockText = joinedLines.toString();
        }
        if (blockText.isEmpty()) {
            return null;
        }

        Rect rect = block.bounds.toAndroidRect();
        List<Point> corners = new ArrayList<Point>(block.bounds.toAxisAlignedCorners());
        String language = nonNull(block.language);
        return invokeConstructor(blockCtor, blockText, rect, corners, language, lineObjects);
    }

    private ConvertedLine convertLine(OcrResult.OcrLine line) {
        if (line == null || line.bounds == null) {
            return null;
        }

        List<Object> elementObjects = new ArrayList<Object>(
                line.words != null ? line.words.size() : 1);
        StringBuilder joinedWords = new StringBuilder();
        if (line.words != null) {
            for (OcrResult.OcrWord word : line.words) {
                if (word == null || word.bounds == null || word.text == null) {
                    continue;
                }
                String trimmedWord = word.text.trim();
                if (trimmedWord.isEmpty()) {
                    continue;
                }
                Rect wordRect = word.bounds.toAndroidRect();
                List<Point> wordCorners = new ArrayList<Point>(word.bounds.toAxisAlignedCorners());
                String wordLang = nonNull(word.language);
                elementObjects.add(invokeConstructor(
                        elementCtor, trimmedWord, wordRect, wordCorners, wordLang));
                if (joinedWords.length() > 0) {
                    joinedWords.append(' ');
                }
                joinedWords.append(trimmedWord);
            }
        }

        String lineText = nonNull(line.text).trim();
        if (lineText.isEmpty()) {
            lineText = joinedWords.toString();
        }
        if (lineText.isEmpty()) {
            return null;
        }

        String lineLang = nonNull(line.language);
        Rect lineRect = line.bounds.toAndroidRect();
        List<Point> lineCorners = new ArrayList<Point>(line.bounds.toAxisAlignedCorners());

        if (elementObjects.isEmpty()) {
            elementObjects.add(invokeConstructor(
                    elementCtor,
                    lineText,
                    new Rect(lineRect),
                    new ArrayList<Point>(line.bounds.toAxisAlignedCorners()),
                    lineLang));
        }

        float angle = (Float.isNaN(line.angle) || Float.isInfinite(line.angle)) ? 0.0f : line.angle;
        Object gboardLine = invokeConstructor(
                lineCtor, lineText, lineRect, lineCorners, lineLang, elementObjects, angle);
        return new ConvertedLine(gboardLine, lineText);
    }

    private static final class ConvertedLine {
        final Object gboardLine;
        final String text;

        ConvertedLine(Object gboardLine, String text) {
            this.gboardLine = gboardLine;
            this.text = text;
        }
    }

    private static Constructor<?> findNoArgConstructor(Class<?> targetClass) {
        for (Constructor<?> ctor : targetClass.getDeclaredConstructors()) {
            if (ctor.getParameterTypes().length == 0) {
                ctor.setAccessible(true);
                return ctor;
            }
        }
        throw new IllegalArgumentException(
                "Missing no-arg constructor on " + targetClass.getName());
    }

    private static Constructor<?> findConstructor(Class<?> targetClass, Class<?>... expectedTypes) {
        for (Constructor<?> ctor : targetClass.getDeclaredConstructors()) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length != expectedTypes.length) {
                continue;
            }
            boolean match = true;
            for (int i = 0; i < params.length; i++) {
                if (!params[i].equals(expectedTypes[i])) {
                    match = false;
                    break;
                }
            }
            if (match) {
                ctor.setAccessible(true);
                return ctor;
            }
        }
        throw new IllegalArgumentException(
                "Missing expected constructor on " + targetClass.getName());
    }

    private static Method findSetResultMethod(Class<?> taskImplClass) {
        Method candidate = null;
        for (Class<?> current = taskImplClass;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (Modifier.isStatic(method.getModifiers())
                        || method.getReturnType() != void.class) {
                    continue;
                }
                Class<?>[] params = method.getParameterTypes();
                if (params.length == 1 && params[0] == Object.class) {
                    String name = method.getName();
                    if ("setResult".equals(name) || "q".equals(name)) {
                        method.setAccessible(true);
                        return method;
                    }
                    if (candidate == null && !method.isSynthetic()) {
                        candidate = method;
                    } else if (candidate == null) {
                        candidate = method;
                    }
                }
            }
        }
        if (candidate != null) {
            candidate.setAccessible(true);
            return candidate;
        }
        throw new IllegalArgumentException(
                "Missing void(Object) setResult method on " + taskImplClass.getName());
    }

    private static Method findSetExceptionMethod(Class<?> taskImplClass) {
        Method exactCandidate = null;
        Method assignableCandidate = null;
        for (Class<?> current = taskImplClass;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (Modifier.isStatic(method.getModifiers())
                        || method.getReturnType() != void.class) {
                    continue;
                }
                Class<?>[] params = method.getParameterTypes();
                if (params.length == 1 && Exception.class.isAssignableFrom(params[0])) {
                    String name = method.getName();
                    if ("setException".equals(name) || "p".equals(name)) {
                        method.setAccessible(true);
                        return method;
                    }
                    if (params[0] == Exception.class && exactCandidate == null) {
                        exactCandidate = method;
                    } else if (assignableCandidate == null) {
                        assignableCandidate = method;
                    }
                }
            }
        }
        Method resolved = exactCandidate != null ? exactCandidate : assignableCandidate;
        if (resolved != null) {
            resolved.setAccessible(true);
            return resolved;
        }
        throw new IllegalArgumentException(
                "Missing void(Exception) setException method on " + taskImplClass.getName());
    }

    private static Object invokeConstructor(Constructor<?> ctor, Object... args) {
        try {
            return ctor.newInstance(args);
        } catch (InstantiationException e) {
            throw new IllegalStateException("Failed to instantiate " + ctor.getDeclaringClass(), e);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot access " + ctor.getDeclaringClass(), e);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new IllegalStateException("Constructor threw for " + ctor.getDeclaringClass(), cause);
        }
    }

    private static void invokeMethod(Method method, Object target, Object arg) {
        try {
            method.invoke(target, arg);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot access " + method.getName(), e);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new IllegalStateException("Method threw: " + method.getName(), cause);
        }
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
    }
}
