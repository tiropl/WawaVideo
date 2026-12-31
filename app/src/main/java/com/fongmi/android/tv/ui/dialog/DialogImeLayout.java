package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Rect;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public final class DialogImeLayout {

    private static final int TOP_MARGIN_DP = 12;

    private final Window window;
    private final View decor;
    private final View insetSource;
    private final View scrollView;
    private final float maxHeightRatio;
    private final int topMarginPx;
    private final int initialGravity;
    private final int initialY;
    private final int initialScrollHeight;
    private final int initialPaddingLeft;
    private final int initialPaddingTop;
    private final int initialPaddingRight;
    private final int initialPaddingBottom;
    private final ViewTreeObserver.OnGlobalLayoutListener layoutListener;

    private int lastTopInset;
    private int lastBottomInset;
    private int lastImeInset;

    private DialogImeLayout(Window window, View scrollView, float maxHeightRatio) {
        this.window = window;
        this.decor = window.getDecorView();
        this.insetSource = resolveInsetSource(window, decor);
        this.scrollView = scrollView;
        this.maxHeightRatio = maxHeightRatio;
        this.topMarginPx = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                TOP_MARGIN_DP,
                decor.getResources().getDisplayMetrics()
        ));

        WindowManager.LayoutParams attrs = window.getAttributes();
        this.initialGravity = attrs != null ? attrs.gravity : Gravity.CENTER;
        this.initialY = attrs != null ? attrs.y : 0;

        ViewGroup.LayoutParams scrollParams = scrollView.getLayoutParams();
        this.initialScrollHeight = scrollParams != null ? scrollParams.height : ViewGroup.LayoutParams.WRAP_CONTENT;

        this.initialPaddingLeft = decor.getPaddingLeft();
        this.initialPaddingTop = decor.getPaddingTop();
        this.initialPaddingRight = decor.getPaddingRight();
        this.initialPaddingBottom = decor.getPaddingBottom();
        this.layoutListener = this::applyLayout;

        ViewCompat.setOnApplyWindowInsetsListener(insetSource, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            lastTopInset = systemBars.top;
            lastBottomInset = systemBars.bottom;
            lastImeInset = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            applyLayout();
            return insets;
        });
        insetSource.getViewTreeObserver().addOnGlobalLayoutListener(layoutListener);
        update();
    }

    private static View resolveInsetSource(Window dialogWindow, View fallbackDecor) {
        Activity activity = unwrapActivity(dialogWindow.getContext());
        if (activity != null && activity.getWindow() != null) {
            return activity.getWindow().getDecorView();
        }
        return fallbackDecor;
    }

    private static Activity unwrapActivity(Context context) {
        while (context instanceof ContextWrapper wrapper) {
            if (context instanceof Activity activity) return activity;
            context = wrapper.getBaseContext();
        }
        return null;
    }

    public static DialogImeLayout attach(Window window, View scrollView, float maxHeightRatio) {
        return new DialogImeLayout(window, scrollView, maxHeightRatio);
    }

    public static int calculateMaxHeight(int windowHeight, int topInset, int bottomInset, int imeInset, float ratio) {
        int available = Math.max(0, windowHeight - topInset - Math.max(bottomInset, imeInset));
        return (int) (available * ratio);
    }

    public static int calculateBottomPadding(int bottomInset, int imeInset) {
        return imeInset > bottomInset ? imeInset - bottomInset : 0;
    }

    public static int calculateTopOffset(int topInset, int topMarginPx) {
        return Math.max(0, topInset) + Math.max(0, topMarginPx);
    }

    public static boolean isImeVisibleForLegacy(int screenHeight, int visibleBottom) {
        return screenHeight > 0 && (screenHeight - visibleBottom) > screenHeight * 0.15f;
    }

    public void update() {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(insetSource);
        if (insets != null) {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            lastTopInset = systemBars.top;
            lastBottomInset = systemBars.bottom;
            lastImeInset = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
        }
        applyLayout();
    }

    public void detach() {
        ViewCompat.setOnApplyWindowInsetsListener(insetSource, null);
        if (insetSource.getViewTreeObserver().isAlive()) {
            insetSource.getViewTreeObserver().removeOnGlobalLayoutListener(layoutListener);
        }
        restoreLayout();
    }

    private void applyLayout() {
        if (!isImeVisible()) {
            restoreLayout();
            return;
        }

        int targetGravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        int targetY = calculateTopOffset(lastTopInset, topMarginPx);
        WindowManager.LayoutParams attrs = window.getAttributes();
        if (attrs != null && (attrs.gravity != targetGravity || attrs.y != targetY)) {
            attrs.gravity = targetGravity;
            attrs.y = targetY;
            window.setAttributes(attrs);
        }

        // Top-aligned dialog is already anchored above the IME; do not add bottom padding to decor.
        if (decor.getPaddingBottom() != initialPaddingBottom) {
            decor.setPadding(initialPaddingLeft, initialPaddingTop, initialPaddingRight, initialPaddingBottom);
        }

        int maxHeight = resolveMaxHeight();
        if (maxHeight <= 0) return;

        ViewGroup.LayoutParams params = scrollView.getLayoutParams();
        if (params == null) return;

        int contentHeight = measureContentHeight();
        if (contentHeight <= 0) return;

        int desiredHeight = contentHeight > maxHeight ? maxHeight : initialScrollHeight;
        if (params.height != desiredHeight) {
            params.height = desiredHeight;
            scrollView.setLayoutParams(params);
        }
    }

    private void restoreLayout() {
        WindowManager.LayoutParams attrs = window.getAttributes();
        if (attrs != null && (attrs.gravity != initialGravity || attrs.y != initialY)) {
            attrs.gravity = initialGravity;
            attrs.y = initialY;
            window.setAttributes(attrs);
        }

        if (decor.getPaddingBottom() != initialPaddingBottom) {
            decor.setPadding(initialPaddingLeft, initialPaddingTop, initialPaddingRight, initialPaddingBottom);
        }

        ViewGroup.LayoutParams params = scrollView.getLayoutParams();
        if (params != null && params.height != initialScrollHeight) {
            params.height = initialScrollHeight;
            scrollView.setLayoutParams(params);
        }
    }

    private boolean isImeVisible() {
        if (lastImeInset > 0) return true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return false;
        Rect visibleFrame = new Rect();
        insetSource.getWindowVisibleDisplayFrame(visibleFrame);
        return isImeVisibleForLegacy(insetSource.getRootView().getHeight(), visibleFrame.bottom);
    }

    private int resolveMaxHeight() {
        int windowHeight = insetSource.getRootView().getHeight();
        if (lastImeInset > 0 || Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (windowHeight > 0) {
                return calculateMaxHeight(windowHeight, lastTopInset, lastBottomInset, lastImeInset, maxHeightRatio);
            }
        }
        Rect visibleFrame = new Rect();
        insetSource.getWindowVisibleDisplayFrame(visibleFrame);
        return (int) (Math.max(0, visibleFrame.height()) * maxHeightRatio);
    }

    private int measureContentHeight() {
        if (scrollView instanceof ViewGroup group && group.getChildCount() > 0) {
            View child = group.getChildAt(0);
            int width = scrollView.getWidth();
            if (child.getMeasuredHeight() > 0) {
                return child.getMeasuredHeight();
            }
            if (width > 0) {
                child.measure(
                        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                );
                return child.getMeasuredHeight();
            }
        }
        return scrollView.getMeasuredHeight();
    }
}
