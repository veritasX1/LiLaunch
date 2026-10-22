/*
 * Copyright (C) 2021 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.RemoteViews;

import androidx.annotation.UiThread;

import com.android.launcher3.R;
import com.android.launcher3.util.Executors;

/**
 * Launcher AppWidgetHostView with support for rounded corners and a fallback View.
 */
public abstract class BaseLauncherAppWidgetHostView extends NavigableAppWidgetHostView implements LocalColorExtractor.Listener {

    private static final ViewOutlineProvider VIEW_OUTLINE_PROVIDER = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            // Since ShortcutAndWidgetContainer sets clipChildren to false, we should restrict the
            // outline to be the view bounds, otherwise widgets might draw themselves outside of
            // the launcher view. Setting alpha to 0 to match the previous behavior.
            outline.setRect(0, 0, view.getWidth(), view.getHeight());
            outline.setAlpha(.0f);
        }
    };

    protected final LayoutInflater mInflater;

    private final Rect mEnforcedRectangle = new Rect();
    private final float mEnforcedCornerRadius;
    private final ViewOutlineProvider mCornerRadiusEnforcementOutline = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            if (mEnforcedRectangle.isEmpty() || mEnforcedCornerRadius <= 0) {
                outline.setEmpty();
            } else {
                outline.setRoundRect(mEnforcedRectangle, mEnforcedCornerRadius);
            }
        }
    };

    private boolean mIsCornerRadiusEnforced;
    
    // Lawnchair: LocalColorExtractor
    private final LocalColorExtractor mColorExtractor;

    public BaseLauncherAppWidgetHostView(Context context) {
        super(context);

        setExecutor(Executors.THREAD_POOL_EXECUTOR);
        setClipToOutline(true);

        mInflater = LayoutInflater.from(context);
        // LiLaunch (c9d8ee28 Punkt 9): Ecke wie iOS 27 (Kit 0:8901 ff. – alle Widgets r28) statt
        // min(16 dp, Systemradius)
        mEnforcedCornerRadius =
                LILAUNCH_WIDGET_RADIUS_DP * getResources().getDisplayMetrics().density;
        mColorExtractor = LocalColorExtractor.newInstance(getContext());
    }

    @Override
    protected View getErrorView() {
        return mInflater.inflate(R.layout.appwidget_error, this, false);
    }

    /**
     * Fall back to error layout instead of showing widget.
     */
    public void switchToErrorView() {
        // Update the widget with 0 Layout id, to reset the view to error view.
        updateAppWidget(new RemoteViews(getAppWidgetInfo().provider.getPackageName(), 0));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mColorExtractor.setListener(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        mColorExtractor.setListener(null);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        try {
            super.onLayout(changed, left, top, right, bottom);
        } catch (final RuntimeException e) {
            post(this::switchToErrorView);
        }

        enforceRoundedCorners();
    }

    @UiThread
    private void resetRoundedCorners() {
        setOutlineProvider(VIEW_OUTLINE_PROVIDER);
        mIsCornerRadiusEnforced = false;
    }

    @UiThread
    private void enforceRoundedCorners() {
        View background = RoundedCornerEnforcement.findBackground(this);
        // LiLaunch (c9d8ee28 Punkt 9): iOS kennt keine durchsichtigen Widgets – ohne eigenen
        // Hintergrund (z. B. Digitaluhr „Transparent“, weiße Schrift auf hellem Bild unlesbar)
        // liegt das Widget auf einer Platte (LiMaterial THIN wie die „Heute“-Kacheln).
        // findBackground liefert bei mehreren sichtbaren Kindern (Uhrzeit + Datum) die Gruppe
        // statt null – deshalb zählt nur, was wirklich eine Fläche zeichnet (Michelle 0.2.137).
        // Kein Schlagschatten für Widgets mit eigener Fläche: Das Kit zeigt bei Widgets nur
        // innere Schatten (Glaskante, Background 10486:20765), keinen Schatten nach außen.
        boolean plate = needsLiLaunchPlate(background);
        logLiLaunchPlate(plate, background);
        if (plate) {
            showLiLaunchPlate(true);
            return;
        }
        showLiLaunchPlate(false);
        if (mEnforcedCornerRadius <= 0) {
            resetRoundedCorners();
            return;
        }
        if (background == null
                || RoundedCornerEnforcement.hasAppWidgetOptedOut(background)) {
            resetRoundedCorners();
            return;
        }
        RoundedCornerEnforcement.computeRoundedRectangle(this,
                background,
                mEnforcedRectangle);
        setOutlineProvider(mCornerRadiusEnforcementOutline);
        mIsCornerRadiusEnforced = true;
        invalidateOutline();
    }

    /**
     * LiLaunch: Platte nötig, wenn das Widget selbst keine Fläche zeichnet. Eigene Fläche heißt:
     * eine View mit android:id/background (Android-12-Widgets) oder eine View, die mindestens
     * {@link #LILAUNCH_COVER} der Widgetfläche mit einem Hintergrund oder Bild deckt. Eigene
     * Widgets von LiLaunch und Platzhalter beim Laden zeichnen selbst und bekommen keine Platte.
     */
    private boolean needsLiLaunchPlate(@androidx.annotation.Nullable View background) {
        if (this instanceof PendingAppWidgetHostView) return false;
        android.appwidget.AppWidgetProviderInfo info = getAppWidgetInfo();
        if (info != null && info.provider != null
                && getContext().getPackageName().equals(info.provider.getPackageName())) {
            return false;
        }
        if (background == null || background == this || getChildCount() == 0) return true;
        if (getWidth() <= 0 || getHeight() <= 0) return false;
        // android:id/background allein reicht nicht (Michelle 0.2.141, AOSP-Digitaluhr ohne
        // Platte): Auch durchsichtige Widgets tragen die Kennung, damit das System ihre Ecken
        // rundet. Es zählt nur, ob sie wirklich zeichnet – dann ohne Rücksicht auf die Größe.
        if (background.getId() == android.R.id.background && drawsSurface(background)) return false;
        // Ab der Wurzel des Widgets suchen: Die Fläche kann über oder neben background liegen
        return !drawsCover(getChildAt(0), getWidth() * (float) getHeight() * LILAUNCH_COVER);
    }

    @androidx.annotation.Nullable private Boolean mLiLaunchPlateLogged;

    /**
     * Zur Prüfung am Gerät (`adb logcat -s LiLaunchPlate`): je Widget einmal pro Wechsel, welcher
     * Anbieter, ob Platte, und welche Views/Hintergründe die Entscheidung trugen. Nur Klassen und
     * Kennungen, keine Inhalte.
     */
    private void logLiLaunchPlate(boolean plate, @androidx.annotation.Nullable View background) {
        // Nur in Testfassungen: nennt die Widget-Anbieter (Richard 0.2.144)
        if (!com.android.launcher3.BuildConfig.DEBUG) return;
        if (mLiLaunchPlateLogged != null && mLiLaunchPlateLogged == plate) return;
        mLiLaunchPlateLogged = plate;
        android.appwidget.AppWidgetProviderInfo info = getAppWidgetInfo();
        View root = getChildCount() > 0 ? getChildAt(0) : null;
        Log.d("LiLaunchPlate", (info != null ? info.provider.flattenToShortString() : "?")
                + " plate=" + plate + " size=" + getWidth() + "x" + getHeight()
                + " root=" + describe(root) + " background=" + describe(background));
    }

    private String describe(@androidx.annotation.Nullable View view) {
        if (view == null) return "null";
        Drawable bg = view.getBackground();
        return view.getClass().getSimpleName()
                + (view.getId() == android.R.id.background ? "(android:id/background)" : "")
                + " " + view.getWidth() + "x" + view.getHeight()
                + " bg=" + (bg == null ? "null" : bg.getClass().getSimpleName()
                        + " deckung=" + Math.round(coverage(bg, view) * 100) + "%");
    }

    /**
     * Zeichnet [view] selbst eine Fläche (Hintergrund oder Bild), die Text trägt? Gemessen wird
     * die mittlere Deckkraft des Gezeichneten (Stichprobe in ein kleines Bitmap): Das deckt jede
     * Drawable-Art samt Tönung ab – Ripple in Ruhe, leere Zustandsliste, fast durchsichtige Form
     * der AOSP-Digitaluhr (Michelle 0.2.144) zählen nicht.
     */
    private boolean drawsSurface(View view) {
        if (view.getVisibility() != VISIBLE || view.getAlpha() <= 0f) return false;
        if (coverage(view.getBackground(), view) >= LILAUNCH_MIN_SURFACE) return true;
        return view instanceof ImageView
                && coverage(((ImageView) view).getDrawable(), view) >= LILAUNCH_MIN_SURFACE;
    }

    private final java.util.WeakHashMap<Drawable, Float> mLiLaunchCoverage =
            new java.util.WeakHashMap<>();

    /** Mittlere Deckkraft 0–1 von [drawable] auf der Fläche von [view]; zwischengespeichert. */
    private float coverage(@androidx.annotation.Nullable Drawable drawable, View view) {
        if (drawable == null || !drawable.isVisible()) return 0f;
        Float known = mLiLaunchCoverage.get(drawable);
        if (known != null) return known;
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 0 || h <= 0) return 0f;
        Bitmap sample = Bitmap.createBitmap(
                COVERAGE_SAMPLE, COVERAGE_SAMPLE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sample);
        Rect bounds = drawable.copyBounds();
        // Vor dem ersten Zeichnen hat der Hintergrund noch keine Grenzen: dann die der View
        boolean ownBounds = bounds.isEmpty();
        if (ownBounds) drawable.setBounds(0, 0, w, h);
        Rect used = drawable.getBounds();
        canvas.scale(COVERAGE_SAMPLE / (float) used.width(),
                COVERAGE_SAMPLE / (float) used.height());
        canvas.translate(-used.left, -used.top);
        try {
            drawable.draw(canvas);
        } catch (RuntimeException e) {
            // z. B. Hardware-Bitmap, die in Software nicht zeichnet: gilt als eigene Fläche
            sample.recycle();
            if (ownBounds) drawable.setBounds(bounds);
            mLiLaunchCoverage.put(drawable, 1f);
            return 1f;
        }
        if (ownBounds) drawable.setBounds(bounds);
        int[] pixels = new int[COVERAGE_SAMPLE * COVERAGE_SAMPLE];
        sample.getPixels(pixels, 0, COVERAGE_SAMPLE, 0, 0, COVERAGE_SAMPLE, COVERAGE_SAMPLE);
        sample.recycle();
        long sum = 0;
        for (int p : pixels) sum += Color.alpha(p);
        float result = sum / (255f * pixels.length);
        mLiLaunchCoverage.put(drawable, result);
        return result;
    }

    private boolean drawsCover(View view, float minArea) {
        if (view.getVisibility() != VISIBLE || view.getAlpha() <= 0f) return false;
        if (view.getWidth() * (float) view.getHeight() < minArea) return false;
        if (drawsSurface(view)) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (drawsCover(group.getChildAt(i), minArea)) return true;
            }
        }
        return false;
    }

    @androidx.annotation.Nullable private Drawable mLiLaunchPlate;
    // Schwarz 10 % als Mindesttönung (Michelle 22.10. geeicht, be035c82); die Schrift sichert die Abdunklung
    // nach Kontrast (3:1, MaterialPlateDrawable). Den Rest deckt das Widget selbst (eigener Hintergrund der App).
    // Bis 0.2.197 40 % – zu dunkel gegenüber Dock und Ordner (Olaf 22.10.)
    private static final int LILAUNCH_PLATE_COLOR = 0x1A000000;
    // Fokusrahmen von LauncherAppWidgetHostView, kommt zurück, wenn die Platte wegfällt
    @androidx.annotation.Nullable private Drawable mBackgroundBeforePlate;

    @UiThread
    private void showLiLaunchPlate(boolean show) {
        if (show == (mLiLaunchPlate != null)) return;
        if (show) {
            mBackgroundBeforePlate = getBackground();
            // Dunkle, durchscheinende Platte (Schwarz 40 %): Fremde Widgets ohne eigene Fläche tragen
            // fast immer weiße Schrift (Digitaluhr). Das helle THIN-Material bzw. seine deckende
            // Ersatzfläche #EDEDF0 machte die Uhrzeit unlesbar (Michelle 0.2.145, Olafs Startbildschirm)
            // Seit 0.2.152 als Liquid Glass „Clear“ wie die Widgets in iOS 27 (5bcd0bf6, Michelle 0.2.150
            // „flach“): unscharfer Ausschnitt mit Linse, darüber die Abdunklung, Innenglanz, Lichtkante
            // und Rand; ohne Fassung (fremdes Bild) oder Unschärfe die bisherige Platte
            mLiLaunchPlate = new app.lawnchair.wallpaper.MaterialPlateDrawable(this,
                    li.material.LiMaterial.ULTRA_THIN, mEnforcedCornerRadius, false,
                    li.material.LiGlas.CLEAR, false, LILAUNCH_PLATE_COLOR, LILAUNCH_PLATE_COLOR, true, true);
            setBackground(mLiLaunchPlate);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                            Math.min(mEnforcedCornerRadius,
                                    Math.min(view.getWidth(), view.getHeight()) / 2f));
                }
            });
            mIsCornerRadiusEnforced = true;
        } else {
            setBackground(mBackgroundBeforePlate);
            mBackgroundBeforePlate = null;
            mLiLaunchPlate = null;
            resetRoundedCorners();
        }
        invalidateOutline();
    }

    // Kit 27 „Home Screen Widget – iPhone“ (143:214872): alle Größen r28, Glättung 60 % (die
    // Glättung kann Outline nicht, die Ecke bleibt kreisförmig)
    private static final float LILAUNCH_WIDGET_RADIUS_DP = 28f;
    // Unter halber Deckkraft trägt eine Fläche keinen Text (Annahme; iOS-Widgets sind deckend)
    private static final float LILAUNCH_MIN_SURFACE = 0.5f;
    // Kantenlänge der Stichprobe in Pixeln
    private static final int COVERAGE_SAMPLE = 16;
    // Ab diesem Anteil der Widgetfläche gilt ein Hintergrund oder Bild als eigene Platte
    private static final float LILAUNCH_COVER = 0.9f;

    /** Returns the corner radius currently enforced, in pixels. */
    public float getEnforcedCornerRadius() {
        return mEnforcedCornerRadius;
    }

    /** Returns true if the corner radius are enforced for this App Widget. */
    public boolean hasEnforcedCornerRadius() {
        return mIsCornerRadiusEnforced;
    }
}
