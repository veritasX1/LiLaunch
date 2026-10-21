/*
 * Copyright 2026, LiSoftware
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.android.launcher3.dot;

import static android.graphics.Paint.ANTI_ALIAS_FLAG;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import androidx.annotation.ColorInt;

import com.android.launcher3.icons.DotRenderer;

/**
 * LiLaunch: Kennzeichen wie iOS 18 – roter Kreis mit weißer Zahl, ab zwei Ziffern eine Kapsel,
 * die volle Zahl (bis 9999, siehe {@link DotInfo#MAX_COUNT}). Ohne Zahl zeichnet die
 * Oberklasse wie gewohnt einen Punkt.
 */
public class IosBadgeRenderer extends DotRenderer {

    // Durchmesser als Anteil der Symbolgröße (iOS: ≈ 23 pt bei 60 pt)
    private static final float BADGE_SIZE = 0.37f;
    private static final float TEXT_SIZE = 0.6f;
    // Seitlicher Innenabstand einer Kapsel, als Anteil der Höhe
    private static final float PILL_PADDING = 0.3f;

    // systemRed hell, Kit iOS 27
    @ColorInt private static final int IOS_RED = 0xFFFF383C;

    private final float mHeight;
    @ColorInt private final int mBadgeColor;
    @ColorInt private final int mTextColor;
    private final Paint mBadgePaint = new Paint(ANTI_ALIAS_FLAG);
    private final Paint mTextPaint = new Paint(ANTI_ALIAS_FLAG);
    private final Rect mTextBounds = new Rect();
    private final RectF mBadgeRect = new RectF();

    public IosBadgeRenderer(int iconSizePx, Path iconShapePath, int pathSize,
            @ColorInt int badgeColor, @ColorInt int textColor) {
        super(iconSizePx, iconShapePath, pathSize);
        mHeight = Math.max(1, Math.round(BADGE_SIZE * iconSizePx));
        mBadgeColor = badgeColor != 0 ? badgeColor : IOS_RED;
        mTextColor = textColor != 0 ? textColor : Color.WHITE;
        mBadgePaint.setColor(mBadgeColor);
        mTextPaint.setColor(mTextColor);
        mTextPaint.setTextSize(mHeight * TEXT_SIZE);
        mTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        mTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    public void draw(Canvas canvas, DrawParams params, int numNotifications) {
        if (numNotifications <= 0) {
            params.dotColor = mBadgeColor;
            draw(canvas, params);
            return;
        }
        String text = String.valueOf(Math.min(numNotifications, DotInfo.MAX_COUNT));
        mTextPaint.getTextBounds(text, 0, text.length(), mTextBounds);
        float width = Math.max(mHeight, mTextBounds.width() + 2 * PILL_PADDING * mHeight);

        Rect iconBounds = params.iconBounds;
        float[] position = params.leftAlign ? getLeftDotPosition() : getRightDotPosition();
        float centerX = iconBounds.left + iconBounds.width() * position[0];
        float centerY = iconBounds.top + iconBounds.height() * position[1];

        // Wie die Oberklasse: ganz innerhalb der Zeichenfläche bleiben
        Rect clip = canvas.getClipBounds();
        centerX = Math.max(clip.left + width / 2, Math.min(clip.right - width / 2, centerX));
        centerY = Math.max(clip.top + mHeight / 2, centerY);

        canvas.save();
        canvas.translate(centerX, centerY);
        canvas.scale(params.scale, params.scale);
        mBadgeRect.set(-width / 2, -mHeight / 2, width / 2, mHeight / 2);
        canvas.drawRoundRect(mBadgeRect, mHeight / 2, mHeight / 2, mBadgePaint);
        canvas.drawText(text, 0, -mTextBounds.exactCenterY(), mTextPaint);
        canvas.restore();
    }
}
