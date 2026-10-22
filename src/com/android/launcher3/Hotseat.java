/*
 * Copyright (C) 2011 The Android Open Source Project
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
 *
 * Modifications copyright 2025 Lawnchair
 */

package com.android.launcher3;

import static android.view.View.MeasureSpec.makeMeasureSpec;

import static com.android.launcher3.LauncherAnimUtils.VIEW_TRANSLATE_X;
import static com.android.launcher3.util.MultiTranslateDelegate.INDEX_BUBBLE_ADJUSTMENT_ANIM;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.util.AttributeSet;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewDebug;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.IntDef;
import androidx.annotation.Nullable;

import com.android.launcher3.accessibility.DragAndDropAccessibilityDelegate;
import com.android.launcher3.celllayout.CellLayoutLayoutParams;
import com.android.launcher3.dragndrop.DragController;
import com.android.launcher3.dragndrop.DragOptions;
import com.android.launcher3.pageindicators.PageIndicatorDots;
import com.android.launcher3.util.HorizontalInsettableView;
import com.android.launcher3.util.MultiPropertyFactory;
import com.android.launcher3.util.MultiPropertyFactory.MultiProperty;
import com.android.launcher3.util.MultiTranslateDelegate;
import com.android.launcher3.util.MultiValueAlpha;
import com.android.launcher3.views.ActivityContext;

import java.io.PrintWriter;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import app.lawnchair.hotseat.DisabledHotseat;
import app.lawnchair.hotseat.HotseatMode;
import app.lawnchair.hotseat.HotseatPagedView;
import app.lawnchair.hotseat.LawnchairHotseat;
import app.lawnchair.preferences.PreferenceManager;
import app.lawnchair.preferences2.PreferenceCacheExtensionsKt;
import app.lawnchair.preferences2.PreferenceManager2;
import app.lawnchair.theme.color.ColorOption;
import app.lawnchair.wallpaper.BackdropPainter;
import li.material.LiEcke;
import li.material.LiGlas;
import li.material.LiMaterial;
import li.material.LiMaterialRegel;

/**
 * View class that represents the bottom dock of the home screen.
 * Hosts a {@link app.lawnchair.hotseat.HotseatPagedView} of icon grids plus an optional QSB.
 */
public class Hotseat extends FrameLayout implements Insettable {

    public static final int ALPHA_CHANNEL_TASKBAR_ALIGNMENT = 0;
    public static final int ALPHA_CHANNEL_PREVIEW_RENDERER = 1;
    public static final int ALPHA_CHANNEL_TASKBAR_STASH = 2;
    public static final int ALPHA_CHANNEL_ASSISTANT_VISIBILITY = 3;
    public static final int ALPHA_CHANNEL_CHANNELS_COUNT = 4;

    @Retention(RetentionPolicy.RUNTIME)
    @IntDef({ALPHA_CHANNEL_TASKBAR_ALIGNMENT, ALPHA_CHANNEL_PREVIEW_RENDERER,
            ALPHA_CHANNEL_TASKBAR_STASH, ALPHA_CHANNEL_ASSISTANT_VISIBILITY})
    public @interface HotseatQsbAlphaId {
    }

    public static final int ICONS_TRANSLATION_X_NAV_BAR_ALIGNMENT = 0;
    public static final int ICONS_TRANSLATION_X_CHANNELS_COUNT = 1;

    @Retention(RetentionPolicy.RUNTIME)
    @IntDef({ICONS_TRANSLATION_X_NAV_BAR_ALIGNMENT})
    public @interface IconsTranslationX {
    }

    // Ratio of empty space, qsb should take up to appear visually centered.
    public static final float QSB_CENTER_FACTOR = .325f;
    private static final int BUBBLE_BAR_ADJUSTMENT_ANIMATION_DURATION_MS = 250;
    private static final int DOCK_PAGE_INDICATOR_HEIGHT_DP = 8;

    @ViewDebug.ExportedProperty(category = "launcher")
    private boolean mHasVerticalHotseat;
    private Workspace<?> mWorkspace;
    private boolean mSendTouchToWorkspace;
    private boolean mSendTouchToPager;
    private final MultiValueAlpha mIconsAlphaChannels;
    private final MultiValueAlpha mQsbAlphaChannels;

    private @Nullable MultiProperty mQsbTranslationX;

    private final MultiPropertyFactory mIconsTranslationXFactory;

    private final View mQsb;
    private final FrameLayout mIconsContainer;
    private final HotseatPagedView mPagedView;
    private final PageIndicatorDots mPageIndicator;
    private final int mPageIndicatorHeight;

    private final ActivityContext mActivity;

    // LiLaunch: schwebendes Dock wie iOS 18 – Ränder nach Apples Sketch-Vorlage (Richard, 7a3e3c20):
    // Innenabstand oben/unten 19 pt, seitlich 16 pt zum Bildschirm (× 432/402 ≈ 1,075 → dp)
    // Die Symbolgrenzen reichen oben und unten ≈ 3 dp über die sichtbare Platte hinaus; 17/17 ergibt je
    // ≈ 20 dp um die Platte (Michelle 0.2.68: 24,8/20,0 bei 22/17, gemessen am Telefon-Symbol, Klein)
    // ad026645 (Kit 27): Platte 103 = Symbol 64 + 20 oben + 19 unten; vom 69,6-Rechteck (64 / 0,92)
    // aus also 17,2 / 16,2. Seitlich 17 pt × 1,0746 ≈ 18 dp
    private static final int FLOATING_DOCK_ICON_MARGIN_TOP_DP = 17;
    private static final int FLOATING_DOCK_ICON_MARGIN_BOTTOM_DP = 16;
    private static final int FLOATING_DOCK_SIDE_MARGIN_DP = 18;
    // Symbole tiefer: iOS-Dock endet 17 pt (≈ 18 dp) über dem Bildschirmrand (Michelle 0.2.67: 29,2 dp bei 12).
    // ad026645: Mit dem größeren Symbol wächst die Leiste um 6,8 dp (Zelle = 1,125 × Symbol, dazu die halbe
    // Zelle als „space“), die untere Polsterung (Leiste − Zelle) um 2 dp – das Symbol stand 2 dp höher,
    // unten frei 20,0 statt 18 (Michelle 0.2.156). 26 ergibt 18,2
    private static final int FLOATING_DOCK_ICON_SHIFT_DP = 26;
    /** Vorgabe der Dock-Ecken (dp); steht sie unverändert, richten sich die Ecken nach der Dock-Höhe. */
    public static final float FLOATING_DOCK_DEFAULT_CORNER_DP = 44f;
    /** Kit 27 (Richard 21.10.): Dock-Platte 368 × 103, Ecke 38, Glättung 60 % – Radius 38/103 der Höhe. */
    private static final float FLOATING_DOCK_CORNER_HEIGHT_FACTOR = 38f / 103f;
    private @Nullable GradientDrawable mFloatingDockBackground;
    private float mFloatingDockCornerRadius;
    private boolean mFloatingDockCornerFollowsHeight;
    private final Paint mFloatingDockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** LiLaunch: Abstand der Dock-Oberkante vom unteren Rand des Docks, -1 ohne Fläche. */
    private int mLiLaunchDockTopFromBottom = -1;
    private final Path mFloatingDockPath = new Path();
    private final Rect mFloatingDockBounds = new Rect();
    // LiLaunch: Liquid Glass (5bcd0bf6) braucht die Fläche als RectF
    private final RectF mFloatingDockGlassBounds = new RectF();
    private final Rect mTempIconBounds = new Rect();
    // LiLaunch: Ausschnitt der unscharfen Fassung des Hintergrundbilds, nur bei Standardfarbe
    private final BackdropPainter mDockBackdrop = new BackdropPainter();
    /** Energiesparen o. Ä. schaltet die Unschärfe ab bzw. wieder an: Dock neu zeichnen. */
    private kotlin.jvm.functions.Function0<kotlin.Unit> mStopBlurWatch = () -> kotlin.Unit.INSTANCE;
    private boolean mFloatingDockMaterial;
    private boolean mDockDebugLogged;

    PreferenceManager2 preferenceManager2;
    PreferenceManager preferenceManager;

    public Hotseat(Context context) {
        this(context, null);
    }

    public Hotseat(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public Hotseat(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        mActivity = ActivityContext.lookupContext(context);

        preferenceManager2 = PreferenceManager2.getInstance(context);
        preferenceManager = PreferenceManager.getInstance(context);
        HotseatMode hotseatMode = PreferenceCacheExtensionsKt.firstCached(preferenceManager2.getHotseatMode());
        var hotseatEnabled = PreferenceCacheExtensionsKt.firstCached(preferenceManager2.isHotseatEnabled());

        if (!hotseatEnabled) {
            hotseatMode = DisabledHotseat.INSTANCE;
        }

        if (!hotseatMode.isAvailable(context)) {
            // The current hotseat mode is not available,
            // setting the hotseat mode to one that is always available
            hotseatMode = LawnchairHotseat.INSTANCE;
            com.patrykmichalik.opto.core.PreferenceExtensionsKt.setBlocking(preferenceManager2.getHotseatMode(), hotseatMode);
        }
        int layoutId = hotseatMode.getLayoutResourceId();

        mIconsContainer = new FrameLayout(context);
        mIconsContainer.setLayoutParams(new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mIconsContainer.setClipChildren(false);
        mIconsContainer.setClipToPadding(false);
        addView(mIconsContainer);

        mPagedView = new HotseatPagedView(context);
        mPagedView.setLayoutParams(new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mIconsContainer.addView(mPagedView);

        mPageIndicatorHeight = Math.round(
                DOCK_PAGE_INDICATOR_HEIGHT_DP * getResources().getDisplayMetrics().density);
        mPageIndicator = new PageIndicatorDots(context);
        LayoutParams indicatorLp = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, mPageIndicatorHeight);
        indicatorLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        mPageIndicator.setLayoutParams(indicatorLp);
        mPageIndicator.setVisibility(GONE);
        mIconsContainer.addView(mPageIndicator);
        mPagedView.setPageIndicator(mPageIndicator);

        if (Flags.enableQsbOnHotseat()) {
            mQsb = LayoutInflater.from(context).inflate(R.layout.qsb_container_hotseat, this,
                    false);
        } else {
            mQsb = LayoutInflater.from(context).inflate(layoutId, this,
                    false);
        }

        addView(mQsb);

        // Create an initial page so alpha/translation channels have a target during construction.
        mPagedView.resetPages(false, null, mActivity.getDeviceProfile());

        mIconsAlphaChannels = new MultiValueAlpha(mIconsContainer, ALPHA_CHANNEL_CHANNELS_COUNT);
        mIconsAlphaChannels.setUpdateVisibility(true);
        if (mQsb instanceof Reorderable qsbReorderable) {
            mQsbTranslationX = qsbReorderable.getTranslateDelegate()
                    .getTranslationX(MultiTranslateDelegate.INDEX_NAV_BAR_ANIM);
        }
        mIconsTranslationXFactory = new MultiPropertyFactory<>(mIconsContainer,
                VIEW_TRANSLATE_X, ICONS_TRANSLATION_X_CHANNELS_COUNT, Float::sum);
        mQsbAlphaChannels = new MultiValueAlpha(mQsb, ALPHA_CHANNEL_CHANNELS_COUNT);
        mQsbAlphaChannels.setUpdateVisibility(true);

        setUpBackground();
        setClipChildren(false);
        setClipToPadding(false);
    }

    private void setUpBackground() {
        if(!preferenceManager.getHotseatBG().get()) return;

        var bgColor = PreferenceCacheExtensionsKt.firstCached(preferenceManager2.getHotseatBackgroundColor());
        var transparency = preferenceManager.getHotseatBGAlpha().get();
        var alphaValue = (transparency * 255) / 100;
        // LiLaunch: ohne eigene Farbwahl mattes „Material“ wie iOS 18, hell und dunkel (keine echte Unschärfe)
        var baseColor = bgColor instanceof ColorOption.Default
                ? LiMaterial.DOCK.ersatz(getContext())
                : bgColor.getColorPreferenceEntry().getLightColor().invoke(getContext());
        mFloatingDockMaterial = bgColor instanceof ColorOption.Default;
        var finalColor = Color.argb(alphaValue, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor));
        int insetHorizontalLeft = preferenceManager.getHotseatBGHorizontalInsetLeft().get();
        int insetHorizontalRight = preferenceManager.getHotseatBGHorizontalInsetRight().get();
        int insetVerticalTop = preferenceManager.getHotseatBGVerticalInsetTop().get();
        int insetVerticalBottom = preferenceManager.getHotseatBGVerticalInsetBottom().get();
        float cornerRadiusDp = PreferenceCacheExtensionsKt.firstCached(
                preferenceManager2.getHotseatBackgroundCornerRadius());
        float cornerRadius = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                cornerRadiusDp,
                getResources().getDisplayMetrics());
        GradientDrawable background = new GradientDrawable();
        background.setColor(finalColor);
        background.setCornerRadius(cornerRadius);
        // LiLaunch: ohne eigene Ränder schwebt das Dock wie iOS 18 um die Symbole (siehe dispatchDraw)
        if (insetHorizontalLeft == 0 && insetHorizontalRight == 0
                && insetVerticalTop == 0 && insetVerticalBottom == 0) {
            mFloatingDockCornerRadius = cornerRadius;
            mFloatingDockCornerFollowsHeight = cornerRadiusDp == FLOATING_DOCK_DEFAULT_CORNER_DP;
            mFloatingDockBackground = background;
            if (mFloatingDockMaterial) {
                mDockBackdrop.watch(this);
            }
            return;
        }
        InsetDrawable bg = new InsetDrawable(background,
                insetHorizontalLeft, insetVerticalTop, insetHorizontalRight, insetVerticalBottom);
        setBackground(bg);
    }

    /** Provides translation X for hotseat icons for the channel. */
    public MultiProperty getIconsTranslationX(@IconsTranslationX int channelId) {
        return mIconsTranslationXFactory.get(channelId);
    }

    /** Provides translation X for hotseat Qsb. */
    @Nullable
    public MultiProperty getQsbTranslationX() {
        return mQsbTranslationX;
    }

    public HotseatPagedView getPagedView() {
        return mPagedView;
    }

    /** Returns the CellLayout for the given dock page. */
    @Nullable
    public CellLayout getPageAt(int page) {
        return mPagedView.getPageAt(page);
    }

    /** Returns the currently visible dock page layout. */
    @Nullable
    public CellLayout getCurrentPageLayout() {
        return mPagedView.getCurrentCellLayout();
    }

    /** Returns all dock page layouts. */
    public CellLayout[] getPageLayouts() {
        int count = mPagedView.getPageCount();
        CellLayout[] pages = new CellLayout[count];
        for (int i = 0; i < count; i++) {
            pages[i] = mPagedView.getPageAt(i);
        }
        return pages;
    }

    /** Whether {@code layout} is one of this hotseat's page CellLayouts. */
    public boolean isHotseatPage(View layout) {
        if (!(layout instanceof CellLayout)) {
            return false;
        }
        return layout.getParent() == mPagedView;
    }

    /**
     * Returns orientation specific cell X given invariant order in the hotseat
     */
    public int getCellXFromOrder(int rank) {
        if (mHasVerticalHotseat) {
            return 0;
        }
        DeviceProfile dp = mActivity.getDeviceProfile();
        int numColumns = dp.numShownHotseatIcons;
        int localRank = getLocalRank(rank, dp);
        return localRank % numColumns;
    }

    /**
     * Returns orientation specific cell Y given invariant order in the hotseat
     */
    public int getCellYFromOrder(int rank) {
        if (mHasVerticalHotseat) {
            CellLayout page = getCurrentPageLayout();
            int countY = page != null ? page.getCountY() : mActivity.getDeviceProfile().numShownHotseatIcons;
            return countY - (rank + 1);
        }
        DeviceProfile dp = mActivity.getDeviceProfile();
        int numColumns = dp.numShownHotseatIcons;
        int localRank = getLocalRank(rank, dp);
        return localRank / numColumns;
    }

    /** Returns the dock page index for a global hotseat rank. */
    public int getPageFromOrder(int rank) {
        if (mHasVerticalHotseat) {
            return 0;
        }
        DeviceProfile dp = mActivity.getDeviceProfile();
        int slotsPerPage = Math.max(1, dp.numShownHotseatIcons * dp.numHotseatRows);
        return rank / slotsPerPage;
    }

    private static int getLocalRank(int rank, DeviceProfile dp) {
        int slotsPerPage = Math.max(1, dp.numShownHotseatIcons * dp.numHotseatRows);
        return rank % slotsPerPage;
    }

    boolean isHasVerticalHotseat() {
        return mHasVerticalHotseat;
    }

    public void resetLayout(boolean hasVerticalHotseat) {
        ActivityContext activityContext = ActivityContext.lookupContext(getContext());
        boolean bubbleBarEnabled = activityContext.isBubbleBarEnabled();
        boolean hasBubbles = activityContext.hasBubbles();
        mHasVerticalHotseat = hasVerticalHotseat;
        DeviceProfile dp = mActivity.getDeviceProfile();

        mPagedView.resetPages(hasVerticalHotseat, mWorkspace, dp);

        if (bubbleBarEnabled) {
            for (CellLayout page : getPageLayouts()) {
                if (dp.shouldAdjustHotseatForBubbleBar(getContext(), hasBubbles)) {
                    page.getShortcutsAndWidgets().setTranslationProvider(
                            cellX -> dp.getHotseatAdjustedTranslation(getContext(), cellX));
                } else {
                    // LiLaunch: ohne Bubble-Anpassung bleibt die iOS-Zentrierung (49464302)
                    page.getShortcutsAndWidgets().setTranslationProvider(
                            liLaunchTranslationProvider(page));
                }
            }
            if (mQsb instanceof HorizontalInsettableView) {
                HorizontalInsettableView insettableQsb = (HorizontalInsettableView) mQsb;
                if (dp.shouldAdjustHotseatForBubbleBar(getContext(), hasBubbles)) {
                    final float insetFraction = (float) dp.iconSizePx / dp.hotseatQsbWidth;
                    mQsb.post(() -> insettableQsb.setHorizontalInsets(insetFraction));
                } else {
                    insettableQsb.setHorizontalInsets(0);
                }
            }
        } else if (!hasVerticalHotseat) {
            // LiLaunch: wie iOS 18 stehen weniger als 4 Dock-Symbole mittig (Michelle 49464302)
            for (CellLayout page : getPageLayouts()) {
                page.getShortcutsAndWidgets().setTranslationProvider(
                        liLaunchTranslationProvider(page));
            }
        }
    }

    /** LiLaunch: iOS-Zentrierung im waagrechten Dock, im senkrechten keine Verschiebung. */
    @Nullable
    private ShortcutAndWidgetContainer.TranslationProvider liLaunchTranslationProvider(
            CellLayout page) {
        if (mHasVerticalHotseat) return null;
        return cellX -> getLiLaunchCenteringTranslation(page, cellX);
    }

    /**
     * LiLaunch: Verschiebung, mit der die belegten Dock-Zellen lückenlos und mittig stehen. Nur die
     * Darstellung ändert sich, die gespeicherten Zellen bleiben. Beim Ziehen gilt das echte Raster,
     * damit Ablegen und Platzmachen dort passieren, wo der Finger ist.
     */
    private float getLiLaunchCenteringTranslation(CellLayout page, int cellX) {
        DragController dragController = mActivity.getDragController();
        if (dragController != null && dragController.isDragging()) return 0;
        int columns = page.getCountX();
        boolean[] used = new boolean[columns];
        int count = 0;
        ShortcutAndWidgetContainer items = page.getShortcutsAndWidgets();
        for (int i = 0; i < items.getChildCount(); i++) {
            if (!(items.getChildAt(i).getLayoutParams() instanceof CellLayoutLayoutParams lp)) continue;
            if (lp.cellHSpan != 1) return 0;
            int x = lp.getCellX();
            if (x >= 0 && x < columns && !used[x]) {
                used[x] = true;
                count++;
            }
        }
        if (count == 0 || count >= columns || cellX < 0 || cellX >= columns || !used[cellX]) return 0;
        int rank = 0;
        for (int i = 0; i < cellX; i++) {
            if (used[i]) rank++;
        }
        page.cellToRect(0, 0, 1, 1, mTempIconBounds);
        int first = mTempIconBounds.left;
        page.cellToRect(1, 0, 1, 1, mTempIconBounds);
        float pitch = mTempIconBounds.left - first;
        return (rank + (columns - count) / 2f - cellX) * pitch;
    }

    // LiLaunch: Beim Start und Ende eines Ziehens die Zentrierung neu anwenden
    private final DragController.DragListener mLiLaunchDragListener = new DragController.DragListener() {
        @Override
        public void onDragStart(DropTarget.DragObject dragObject, DragOptions options) {
            relayoutLiLaunchPages();
        }

        @Override
        public void onDragEnd() {
            relayoutLiLaunchPages();
        }
    };

    private void relayoutLiLaunchPages() {
        for (CellLayout page : getPageLayouts()) {
            page.getShortcutsAndWidgets().requestLayout();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        DragController dragController = mActivity.getDragController();
        if (dragController != null) dragController.addDragListener(mLiLaunchDragListener);
        mStopBlurWatch = LiMaterialRegel.beobachten(getContext(), enabled -> {
            invalidate();
            return kotlin.Unit.INSTANCE;
        });
    }

    @Override
    protected void onDetachedFromWindow() {
        DragController dragController = mActivity.getDragController();
        if (dragController != null) dragController.removeDragListener(mLiLaunchDragListener);
        mStopBlurWatch.invoke();
        super.onDetachedFromWindow();
    }

    /**
     * Adjust the hotseat icons for the bubble bar.
     */
    public void adjustForBubbleBar(boolean isBubbleBarVisible) {
        DeviceProfile dp = mActivity.getDeviceProfile();
        boolean shouldAdjust = isBubbleBarVisible
                && dp.shouldAdjustHotseatOrQsbForBubbleBar(getContext());
        boolean shouldAdjustHotseat = shouldAdjust
                && dp.shouldAlignBubbleBarWithHotseat();
        AnimatorSet animatorSet = new AnimatorSet();
        for (CellLayout page : getPageLayouts()) {
            ShortcutAndWidgetContainer icons = page.getShortcutsAndWidgets();
            if (shouldAdjustHotseat) {
                icons.setTranslationProvider(
                        cellX -> dp.getHotseatAdjustedTranslation(getContext(), cellX));
            } else {
                // LiLaunch: statt null die iOS-Zentrierung (49464302)
                icons.setTranslationProvider(liLaunchTranslationProvider(page));
            }
            ShortcutAndWidgetContainer.TranslationProvider provider = icons.getTranslationProvider();
            for (int i = 0; i < icons.getChildCount(); i++) {
                View child = icons.getChildAt(i);
                if (child.getLayoutParams() instanceof CellLayoutLayoutParams lp) {
                    float tx = provider != null ? provider.getTranslationX(lp.getCellX()) : 0;
                    if (child instanceof Reorderable) {
                        MultiTranslateDelegate mtd = ((Reorderable) child).getTranslateDelegate();
                        animatorSet.play(
                                mtd.getTranslationX(INDEX_BUBBLE_ADJUSTMENT_ANIM).animateToValue(tx));
                    } else {
                        animatorSet.play(ObjectAnimator.ofFloat(child, VIEW_TRANSLATE_X, tx));
                    }
                }
            }
        }
        boolean shouldAdjustQsb =
                shouldAdjustHotseat || (shouldAdjust && dp.shouldAlignBubbleBarWithQSB());
        if (mQsb instanceof HorizontalInsettableView horizontalInsettableQsb) {
            final float currentInsetFraction = horizontalInsettableQsb.getHorizontalInsets();
            final float targetInsetFraction = shouldAdjustQsb
                    ? (float) dp.iconSizePx / dp.hotseatQsbWidth : 0;
            ValueAnimator qsbAnimator =
                    ValueAnimator.ofFloat(currentInsetFraction, targetInsetFraction);
            qsbAnimator.addUpdateListener(animation -> {
                float insetFraction = (float) animation.getAnimatedValue();
                horizontalInsettableQsb.setHorizontalInsets(insetFraction);
            });
            animatorSet.play(qsbAnimator);
        }
        animatorSet.setDuration(BUBBLE_BAR_ADJUSTMENT_ANIMATION_DURATION_MS).start();
    }

    @Override
    public void setInsets(Rect insets) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
        DeviceProfile grid = mActivity.getDeviceProfile();

        if (grid.isVerticalBarLayout()) {
            mQsb.setVisibility(View.GONE);
            mPageIndicator.setVisibility(GONE);
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            if (grid.isSeascape()) {
                lp.gravity = Gravity.LEFT;
                lp.width = grid.hotseatBarSizePx + insets.left;
            } else {
                lp.gravity = Gravity.RIGHT;
                lp.width = grid.hotseatBarSizePx + insets.right;
            }
        } else {
            mQsb.setVisibility(View.VISIBLE);
            lp.gravity = Gravity.BOTTOM;
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = grid.hotseatBarSizePx;
        }

        Rect padding = grid.getHotseatLayoutPadding(getContext());
        if (mFloatingDockBackground != null && !grid.isVerticalBarLayout()) {
            // LiLaunch: Symbole etwas tiefer, damit über ihnen Platz für die Dock-Fläche bleibt
            // Die Dock-Fläche darf wie bei iOS in den Bereich der Gestenleiste reichen, die Symbole
            // bleiben darüber; daher nur durch die untere Polsterung selbst begrenzt
            int shift = Math.min(dpToPx(FLOATING_DOCK_ICON_SHIFT_DP), Math.max(0, padding.bottom));
            padding.top += shift;
            padding.bottom -= shift;
        }
        setPadding(padding.left, padding.top, padding.right, padding.bottom);
        setLayoutParams(lp);
        InsettableFrameLayout.dispatchInsets(this, insets);
    }

    public void setWorkspace(Workspace<?> w) {
        mWorkspace = w;
        for (CellLayout page : getPageLayouts()) {
            page.setCellLayoutContainer(w);
        }
    }

    private boolean isTouchOnQsb(MotionEvent ev) {
        if (mQsb == null || mQsb.getVisibility() != VISIBLE) {
            return false;
        }
        float x = ev.getX();
        float y = ev.getY();
        return x >= mQsb.getLeft() && x < mQsb.getRight()
                && y >= mQsb.getTop() && y < mQsb.getBottom();
    }

    private MotionEvent obtainPagerEvent(MotionEvent ev) {
        MotionEvent pagerEv = MotionEvent.obtain(ev);
        pagerEv.offsetLocation(-mIconsContainer.getLeft() - mPagedView.getLeft(),
                -mIconsContainer.getTop() - mPagedView.getTop());
        return pagerEv;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int yThreshold = getMeasuredHeight() - getPaddingBottom();
        if (ev.getY() > yThreshold || isTouchOnQsb(ev)) {
            return false;
        }

        // Multi-page dock: own the icon-band stream and dispatch it to the pager so empty
        // pages can still scroll (same pattern as single-page workspace forwarding).
        if (mPagedView.isPagingEnabled()) {
            final int action = ev.getAction() & MotionEvent.ACTION_MASK;
            if (action == MotionEvent.ACTION_DOWN) {
                mSendTouchToPager = true;
                mSendTouchToWorkspace = false;
            }
            return mSendTouchToPager;
        }

        // Single-page dock: forward horizontal swipes to workspace.
        if (mWorkspace != null) {
            mSendTouchToWorkspace = mWorkspace.onInterceptTouchEvent(ev);
            return mSendTouchToWorkspace;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (mSendTouchToPager) {
            MotionEvent pagerEv = obtainPagerEvent(event);
            boolean handled = mPagedView.dispatchTouchEvent(pagerEv);
            pagerEv.recycle();
            final int action = event.getAction() & MotionEvent.ACTION_MASK;
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                mSendTouchToPager = false;
            }
            return handled;
        }
        if (mSendTouchToWorkspace) {
            final int action = event.getAction();
            switch (action & MotionEvent.ACTION_MASK) {
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    mSendTouchToWorkspace = false;
            }
            return mWorkspace.onTouchEvent(event);
        }
        return false;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int heightSize = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(widthSize, heightSize);

        int paddingLeft = getPaddingLeft();
        int paddingRight = getPaddingRight();
        int paddingTop = getPaddingTop();
        int paddingBottom = getPaddingBottom();

        DeviceProfile dp = mActivity.getDeviceProfile();
        boolean showIndicator = mPagedView.isPagingEnabled() && !dp.isVerticalBarLayout();
        int indicatorSpace = showIndicator ? mPageIndicatorHeight : 0;

        int pagerWidth = widthSize - paddingLeft - paddingRight;
        int pagerHeight = heightSize - paddingTop - paddingBottom;
        mIconsContainer.measure(
                makeMeasureSpec(Math.max(0, pagerWidth), MeasureSpec.EXACTLY),
                makeMeasureSpec(Math.max(0, pagerHeight), MeasureSpec.EXACTLY));

        int pageHeight = Math.max(0, pagerHeight - indicatorSpace);
        mPagedView.measure(
                makeMeasureSpec(Math.max(0, pagerWidth), MeasureSpec.EXACTLY),
                makeMeasureSpec(pageHeight, MeasureSpec.EXACTLY));

        if (showIndicator) {
            mPageIndicator.measure(
                    makeMeasureSpec(Math.max(0, pagerWidth), MeasureSpec.EXACTLY),
                    makeMeasureSpec(mPageIndicatorHeight, MeasureSpec.EXACTLY));
        }

        int width;
        if (dp.isQsbInline) {
            width = dp.hotseatQsbWidth;
        } else {
            width = mPagedView.getMeasuredWidth();
        }

        mQsb.measure(makeMeasureSpec(Math.max(0, width), MeasureSpec.EXACTLY),
                makeMeasureSpec(dp.getHotseatProfile().getQsbHeight(), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l;
        int height = b - t;
        int paddingLeft = getPaddingLeft();
        int paddingRight = getPaddingRight();
        int paddingTop = getPaddingTop();
        int paddingBottom = getPaddingBottom();

        DeviceProfile dp = mActivity.getDeviceProfile();
        mIconsContainer.layout(paddingLeft, paddingTop, width - paddingRight,
                height - paddingBottom);

        int containerWidth = mIconsContainer.getWidth();
        int containerHeight = mIconsContainer.getHeight();
        boolean showIndicator = mPagedView.isPagingEnabled() && !dp.isVerticalBarLayout();
        int indicatorSpace = showIndicator ? mPageIndicatorHeight : 0;

        mPagedView.layout(0, 0, containerWidth, Math.max(0, containerHeight - indicatorSpace));

        if (showIndicator) {
            int indicatorTop = containerHeight - mPageIndicatorHeight;
            mPageIndicator.layout(0, indicatorTop, containerWidth,
                    indicatorTop + mPageIndicatorHeight);
            mPageIndicator.setVisibility(VISIBLE);
        } else {
            mPageIndicator.setVisibility(GONE);
        }

        int qsbMeasuredWidth = mQsb.getMeasuredWidth();
        int left;
        if (dp.isQsbInline) {
            int qsbSpace = dp.hotseatBorderSpace;
            left = Utilities.isRtl(getResources()) ? r - getPaddingRight() + qsbSpace
                    : l + getPaddingLeft() - qsbMeasuredWidth - qsbSpace;
        } else {
            left = (width - qsbMeasuredWidth) / 2;
        }
        int right = left + qsbMeasuredWidth;

        int bottom = height - dp.getQsbOffsetY();
        int top = bottom - dp.getHotseatProfile().getQsbHeight();
        mQsb.layout(left, top, right, bottom);
    }

    /**
     * Sets the alpha value of the specified alpha channel of just our ShortcutAndWidgetContainer.
     */
    public void setIconsAlpha(float alpha, @HotseatQsbAlphaId int channelId) {
        getIconsAlpha(channelId).setValue(alpha);
    }

    /**
     * Sets the alpha value of just our QSB.
     */
    public void setQsbAlpha(float alpha, @HotseatQsbAlphaId int channelId) {
        getQsbAlpha(channelId).setValue(alpha);
    }

    /** Returns the alpha channel for ShortcutAndWidgetContainer */
    public MultiProperty getIconsAlpha(@HotseatQsbAlphaId int channelId) {
        return mIconsAlphaChannels.get(channelId);
    }

    /** Returns the alpha channel for Qsb */
    public MultiProperty getQsbAlpha(@HotseatQsbAlphaId int channelId) {
        return mQsbAlphaChannels.get(channelId);
    }

    /**
     * Returns the QSB inside hotseat
     */
    public View getQsb() {
        return mQsb;
    }

    /** Delegates to the current page's shortcuts container. */
    @Nullable
    public ShortcutAndWidgetContainer getShortcutsAndWidgets() {
        CellLayout page = getCurrentPageLayout();
        return page != null ? page.getShortcutsAndWidgets() : null;
    }

    /** Delegates accessibility drag helper to the current page. */
    @Nullable
    public DragAndDropAccessibilityDelegate getDragAndDropAccessibilityDelegate() {
        CellLayout page = getCurrentPageLayout();
        return page != null ? page.getDragAndDropAccessibilityDelegate() : null;
    }

    /** Dumps the Hotseat internal state */
    public void dump(String prefix, PrintWriter writer) {
        writer.println(prefix + "Hotseat:");
        writer.println(prefix + "\tpages: " + mPagedView.getPageCount()
                + " pagingEnabled=" + mPagedView.isPagingEnabled());
        mIconsAlphaChannels.dump(
                prefix + "\t",
                writer,
                "mIconsAlphaChannels",
                "ALPHA_CHANNEL_TASKBAR_ALIGNMENT",
                "ALPHA_CHANNEL_PREVIEW_RENDERER",
                "ALPHA_CHANNEL_TASKBAR_STASH");
        mQsbAlphaChannels.dump(
                prefix + "\t",
                writer,
                "mQsbAlphaChannels",
                "ALPHA_CHANNEL_TASKBAR_ALIGNMENT",
                "ALPHA_CHANNEL_PREVIEW_RENDERER",
                "ALPHA_CHANNEL_TASKBAR_STASH"
        );
    }


    @Override
    protected void dispatchDraw(Canvas canvas) {
        // LiLaunch: schwebende Dock-Fläche hinter den Symbolen
        if (mFloatingDockBackground != null && !mHasVerticalHotseat) {
            updateFloatingDockBounds();
            if (!mFloatingDockBounds.isEmpty()) {
                drawFloatingDock(canvas);
            } else if (!mDockDebugLogged) {
                mDockDebugLogged = true;
                Log.d("LiLaunchDock", "leer bounds=" + mFloatingDockBounds + " size=" + getWidth() + "x" + getHeight());
            }
            // Seitenpunkte stehen über der Dock-Fläche, nicht über dem Hotseat-Bereich (2c3d6a53)
            int fromBottom = mFloatingDockBounds.isEmpty() ? -1 : getHeight() - mFloatingDockBounds.top;
            if (fromBottom != mLiLaunchDockTopFromBottom) {
                mLiLaunchDockTopFromBottom = fromBottom;
                if (mWorkspace != null) post(mWorkspace::setPageIndicatorInset);
            }
        }
        super.dispatchDraw(canvas);
    }

    /**
     * LiLaunch: Dock-Fläche mit iOS-Ecken. Seit 0.2.151 Figmas Eckenglättung wie im Kit 27 (LiEcke,
     * 5bcd0bf6) statt der eigenen Kurve über 47 % der Höhe (iOS 18). Lawnchairs Cupertino-Ecke nutzt
     * nur etwa die Hälfte der übergebenen Größe (am Gerät gemessen) und taugt dafür nicht.
     */
    private void drawFloatingDock(Canvas canvas) {
        Rect b = mFloatingDockBounds;
        float corner = mFloatingDockCornerFollowsHeight
                ? b.height() * FLOATING_DOCK_CORNER_HEIGHT_FACTOR
                : mFloatingDockCornerRadius;
        corner = Math.min(corner, Math.min(b.width(), b.height()) / 2f);
        Path p = mFloatingDockPath;
        p.reset();
        mFloatingDockGlassBounds.set(b);
        // Figma-Eckenglättung 60 % wie im Kit (LiEcke); bei kleiner Höhe sinkt die Glättung wie in Figma
        LiEcke.rechteck(p, mFloatingDockGlassBounds, corner);
        float alpha = mIconsContainer.getAlpha();
        // LiMaterial DOCK (54abdfce, Werte aus Apples Vorlage); ohne Systemunschärfe die Ersatzfläche wie iOS
        LiMaterial.Rezept rezept = LiMaterial.DOCK.rezept(getContext());
        // Liquid Glass wie iOS 27 (5bcd0bf6): Linse über dem Ausschnitt, Lichtkante über den Schichten
        Paint backdrop = mFloatingDockMaterial && LiMaterialRegel.unschaerfeMoeglich(getContext())
                ? mDockBackdrop.paint(this, -getScrollX(), -getScrollY(), alpha, rezept.getSaettigung(),
                        rezept.getHelligkeit(), LiGlas.DOCK, mFloatingDockGlassBounds, corner, canvas)
                : null;
        if (backdrop != null) {
            // Kit-Schatten des Dockmaterials (y 8, Radius 15, 2 %) vor der Fläche, nur außerhalb
            mDockBackdrop.glasSchattenZeichnen(canvas, this, LiGlas.DOCK, mFloatingDockPath,
                    mFloatingDockGlassBounds, corner, alpha);
            canvas.drawPath(mFloatingDockPath, backdrop);
            Paint edge = mDockBackdrop.glasKante(canvas, this, LiGlas.DOCK, mFloatingDockGlassBounds, corner, alpha);
            if (edge != null) {
                // Unter dem Glas die Füllung des Kit-Dockmaterials (#999999 / #333333 @33 % LUMINOSITY)
                // statt der DOCK-Schichten – die Farben des Hintergrunds bleiben (Richard 21.10.)
                LiMaterial.Rezept fill = LiGlas.DOCK.schichten(LiMaterial.Companion.istDunkel(getContext()));
                if (fill != null) fill.zeichnen(canvas, mFloatingDockPath, mDockBackdrop.tint, alpha);
                canvas.drawPath(mFloatingDockPath, edge);
            } else {
                rezept.zeichnen(canvas, mFloatingDockPath, mDockBackdrop.tint, alpha);
            }
            // Randlinie 0,5 außen plus seitliche Kanten ±1,25 wie im Kit
            mDockBackdrop.glasRandZeichnen(canvas, this, LiGlas.DOCK, mFloatingDockPath,
                    mFloatingDockGlassBounds, alpha);
            return;
        }
        int color = mFloatingDockBackground.getColor() != null
                ? mFloatingDockBackground.getColor().getDefaultColor() : Color.TRANSPARENT;
        // LiLaunch (ad026645, Michelle 0.2.141): Schaltet das System die Unschärfe ab (Energiesparen,
        // erhöhter Kontrast = „Transparenz reduzieren“), deckende Ersatzfläche wie Ordner und Menüs –
        // nicht die durchscheinende Dockfarbe, die nur ohne lesbare Fassung (fremdes Bild) gilt
        if (mFloatingDockMaterial && !LiMaterialRegel.unschaerfeMoeglich(getContext())) {
            color = LiMaterial.DOCK.ersatz(getContext());
        }
        // LiLaunch (9af8e6e9 c, Michelle 0.2.105): in der Einstellungsvorschau fehlt die Platte – einmal melden
        if (!mDockDebugLogged) {
            mDockDebugLogged = true;
            Log.d("LiLaunchDock", "Rückfall bounds=" + b + " color=#" + Integer.toHexString(color)
                    + " alpha=" + alpha + " material=" + mFloatingDockMaterial + " ctx=" + getContext().getClass().getSimpleName());
        }
        mFloatingDockPaint.setColor(color);
        mFloatingDockPaint.setAlpha(Math.round(Color.alpha(color) * mIconsContainer.getAlpha()));
        if (mFloatingDockMaterial) {
            mDockBackdrop.glasSchattenZeichnen(canvas, this, LiGlas.DOCK, mFloatingDockPath,
                    mFloatingDockGlassBounds, corner, alpha);
        }
        // Versuch 9e35469c: ohne Fassung Unschärfe des Compositors, darüber die Füllung des Kits
        LiMaterial.Rezept sfFill = mFloatingDockMaterial && LiMaterialRegel.unschaerfeMoeglich(getContext())
                && mDockBackdrop.systemBlur(canvas, this, LiGlas.DOCK, mFloatingDockGlassBounds, corner, alpha)
                ? LiGlas.DOCK.schichten(LiMaterial.Companion.istDunkel(getContext())) : null;
        if (sfFill != null) {
            sfFill.zeichnen(canvas, mFloatingDockPath, mDockBackdrop.tint, alpha);
        } else {
            canvas.drawPath(mFloatingDockPath, mFloatingDockPaint);
        }
        // Ohne Fassung (fremdes Hintergrundbild, ab Android 13 nicht lesbar) keine Brechung, aber
        // Innenglanz, Lichtkante und Randlinie wie das Glas (5bcd0bf6, Michelle 0.2.122)
        if (mFloatingDockMaterial) {
            Paint edge = mDockBackdrop.glasKante(canvas, this, LiGlas.DOCK, mFloatingDockGlassBounds, corner, alpha);
            if (edge != null) canvas.drawPath(mFloatingDockPath, edge);
            mDockBackdrop.glasRandZeichnen(canvas, this, LiGlas.DOCK, mFloatingDockPath,
                    mFloatingDockGlassBounds, alpha);
        }
    }

    /** LiLaunch: Fläche = Symbole der aktuellen Dock-Seite plus Rand, seitlich mit Abstand zum Bildschirm. */
    private void updateFloatingDockBounds() {
        Rect icons = null;
        CellLayout page = getCurrentPageLayout();
        if (page != null) {
            ViewGroup items = page.getShortcutsAndWidgets();
            for (int i = 0; i < items.getChildCount(); i++) {
                View child = items.getChildAt(i);
                if (child instanceof BubbleTextView) {
                    ((BubbleTextView) child).getIconBounds(mTempIconBounds);
                } else {
                    mTempIconBounds.set(0, 0, child.getWidth(), child.getHeight());
                }
                offsetDescendantRectToMyCoords(child, mTempIconBounds);
                if (icons == null) {
                    icons = new Rect(mTempIconBounds);
                } else {
                    icons.union(mTempIconBounds);
                }
            }
        }
        int top;
        int bottom;
        if (icons != null) {
            top = Math.max(0, icons.top - dpToPx(FLOATING_DOCK_ICON_MARGIN_TOP_DP));
            bottom = Math.min(getHeight(), icons.bottom + dpToPx(FLOATING_DOCK_ICON_MARGIN_BOTTOM_DP));
        } else {
            top = getPaddingTop();
            bottom = getHeight() - getPaddingBottom();
        }
        int side = dpToPx(FLOATING_DOCK_SIDE_MARGIN_DP);
        mFloatingDockBounds.set(side, top, getWidth() - side, bottom);
    }

    /**
     * LiLaunch: Fläche und Eckradius des schwebenden Docks (Hotseat-Koordinaten), z. B. für die
     * Vorschau in „Home-Bildschirm anpassen“ – immer volle Dockbreite (Michelle 0.2.56).
     */
    public float getLiLaunchDockBounds(Rect out) {
        out.set(mFloatingDockBounds);
        float corner = mFloatingDockCornerFollowsHeight
                ? out.height() * FLOATING_DOCK_CORNER_HEIGHT_FACTOR
                : mFloatingDockCornerRadius;
        return Math.min(corner, Math.min(out.width(), out.height()) / 2f);
    }

    /** LiLaunch: Abstand der Dock-Oberkante vom unteren Bildrand, -1 ohne schwebendes Dock. */
    public int getLiLaunchDockTopFromBottom() {
        return mFloatingDockBackground != null && !mHasVerticalHotseat ? mLiLaunchDockTopFromBottom : -1;
    }

    private int dpToPx(int dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()));
    }
}
