package com.android.launcher3.folder;

public class ClippedFolderIconLayoutRule {

    // LiLaunch: Vorschau wie iOS 18 – festes 3×3-Raster, zeilenweise ab oben links
    public static final int MAX_NUM_ITEMS_IN_PREVIEW = 9;
    private static final int PREVIEW_COLUMNS = 3;
    // Anteile an der Ordnerbreite nach Richards Messung an iOS-18-Fotos (da57d6a4): Mini 0,21,
    // Mittenabstand 0,25, Rand ≈ 0,15 × Symbol (3 × 21 + 2 × 4 + 2 × 14,5 = 100)
    private static final float PREVIEW_MARGIN = 0.145f;
    private static final float PREVIEW_ITEM_SIZE = 0.21f;
    private static final float PREVIEW_GAP = 0.04f;
    // Anteil der sichtbaren Cupertino-Form am Bildrechteck eines Symbols. 0,87 (am Gerät, 18.10.)
    // ergab in 0.2.68 Minis von 14,0 statt 13,2 dp (Michelle) – also ≈ 6 % zu groß
    private static final float PREVIEW_VISIBLE_FACTOR = 0.92f;

    public static final float MIN_SCALE = 0.44f;
    public static final float MAX_SCALE = 0.51f;

    // TODO: figure out exact radius for different icons
    private static final float MAX_RADIUS_DILATION = 0.25f;
    // The max amount of overlap the preview items can go outside of the background bounds.
    public static final float ICON_OVERLAP_FACTOR = 1 + (MAX_RADIUS_DILATION / 2f);

    public static final int EXIT_INDEX = -2;
    public static final int ENTER_INDEX = -3;

    private float[] mTmpPoint = new float[2];

    private float mAvailableSpace;
    private float mIconSize;
    private boolean mIsRtl;

    /**
     * initialize the layout rule
     */
    public void init(int availableSpace, float intrinsicIconSize, boolean rtl,
            int numFolderColumns) {
        mAvailableSpace = availableSpace;
        mIconSize = intrinsicIconSize;
        mIsRtl = rtl;
    }

    /**
     * Computes positions for icons in Preview.
     *
     * @param index       index of icon in folder
     * @param curNumItems current number of preview items
     * @param params      params to update for icon
     */
    public PreviewItemDrawingParams computePreviewItemDrawingParams(int index, int curNumItems,
            PreviewItemDrawingParams params) {
        float totalScale = scaleForItem(curNumItems, 0);
        float transX;
        float transY;

        if (index == EXIT_INDEX) {
            // LiLaunch: rechts neben der ersten Reihe hinaus
            getGridPosition(0, PREVIEW_COLUMNS, mTmpPoint);
        } else if (index == ENTER_INDEX) {
            // LiLaunch: von rechts neben der letzten Reihe herein
            getGridPosition(PREVIEW_COLUMNS - 1, PREVIEW_COLUMNS, mTmpPoint);
        } else if (index >= MAX_NUM_ITEMS_IN_PREVIEW) {
            // Items beyond those displayed in the preview are animated to the center
            mTmpPoint[0] = mTmpPoint[1] = mAvailableSpace / 2 - (mIconSize * totalScale) / 2;
        } else {
            getPosition(index, curNumItems, mTmpPoint);
        }

        transX = mTmpPoint[0];
        transY = mTmpPoint[1];

        if (params == null) {
            params = new PreviewItemDrawingParams(transX, transY, totalScale);
        } else {
            params.update(transX, transY, totalScale);
        }
        return params;
    }

    /**
     * Computes positions for icons in folder as part of spring animation. Here both preview icons
     * and the rest of the content icons are animated along the same grid.
     *
     * @param index          index of icon in folder
     * @param numItemsInPage current number of items in page
     * @param params         params to update for icon
     */
    public PreviewItemDrawingParams computeSpringAnimationItemParams(int index, int numItemsInPage,
            int page, PreviewItemDrawingParams params) {
        float totalScale = scaleForItem(numItemsInPage, page);
        float transX;
        float transY;

        // LiLaunch: auch große Ordner im 3er-Raster der Vorschau
        getGridPosition(index / PREVIEW_COLUMNS, index % PREVIEW_COLUMNS, mTmpPoint);

        transX = mTmpPoint[0];
        transY = mTmpPoint[1];

        if (params == null) {
            params = new PreviewItemDrawingParams(transX, transY, totalScale);
        } else {
            params.update(transX, transY, totalScale);
        }
        return params;
    }


    /**
     * LiLaunch: Position im 3×3-Raster der Vorschau (links oben des Symbol-Rechtecks). Das
     * Rechteck ist größer als die sichtbare Symbolform (PREVIEW_VISIBLE_FACTOR), daher wird
     * um den durchsichtigen Rand zurückversetzt.
     */
    private void getGridPosition(int row, int col, float[] result) {
        float step = (PREVIEW_ITEM_SIZE + PREVIEW_GAP) * mAvailableSpace;
        float margin = PREVIEW_MARGIN * mAvailableSpace;
        float inset = (mIconSize * scaleForItem(1, 0)
                - PREVIEW_ITEM_SIZE * mAvailableSpace) / 2;
        if (mIsRtl) {
            col = PREVIEW_COLUMNS - 1 - col;
        }
        result[0] = margin + col * step - inset;
        result[1] = margin + row * step - inset;
    }

    private void getPosition(int index, int curNumItems, float[] result) {
        getGridPosition(index / PREVIEW_COLUMNS, index % PREVIEW_COLUMNS, result);
    }

    /**
     * Calculate Scale for Preview Icons based on current page and number of items in page.
     * @param numItems number of items in page
     * @param page current page of Folder
     * @return scale for icons in Folder
     */
    public float scaleForItem(int numItems, int page) {
        // LiLaunch: Mini-Symbole immer gleich groß, egal wie viele im Ordner liegen
        return PREVIEW_ITEM_SIZE * mAvailableSpace / PREVIEW_VISIBLE_FACTOR / mIconSize;
    }

    public float getIconSize() {
        return mIconSize;
    }
}
