package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardKeyboardEntranceTest {
    private static final class Grid extends View {
        boolean moved;

        Grid(Activity activity) {
            super(activity);
        }

        @Override
        public void setTranslationY(float offset) {
            super.setTranslationY(offset);
            if (offset != 0f) {
                moved = true;
            }
        }
    }

    private static void show(FrameLayout host, Grid grid) {
        host.removeAllViews();
        host.addView(grid);
        grid.layout(0, 0, 600, 300);
        GboardExpressiveLookRuntime.applySafely(grid);
        ShadowLooper.idleMainLooper(350, TimeUnit.MILLISECONDS);
    }

    @Test
    public void switchingToSymbolsAndBackDoesNotReplayEntrance() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            FrameLayout host = new FrameLayout(activity);
            activity.setContentView(host);
            Grid letters = new Grid(activity);
            Grid symbols = new Grid(activity);
            show(host, letters);
            assertTrue(letters.moved);
            letters.moved = false;
            show(host, symbols);
            assertFalse(symbols.moved);
            show(host, letters);
            assertFalse(letters.moved);
        }
    }
}
