/*
 * Copyright (C) 2020 The Android Open Source Project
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
package com.android.launcher3.folder;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.CompletionInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.android.launcher3.ExtendedEditText;
import com.android.launcher3.R;
import app.lawnchair.preferences2.PreferenceCacheExtensionsKt;

import java.util.List;

import app.lawnchair.preferences2.PreferenceManager2;

/**
 * Handles additional edit text functionality to better support folder name suggestion.
 * First, makes suggestion to the InputMethodManager via {@link #displayCompletions(List)}
 * Second, intercepts whether user accepted the suggestion or manually edited their
 * folder names.
 */
public class FolderNameEditText extends ExtendedEditText {
    private static final String TAG = "FolderNameEditText";
    private static final boolean DEBUG = false;

    private final PreferenceManager2 mPreferenceManager2 = PreferenceManager2.getInstance(getContext());

    private boolean mEnteredCompose = false;
    private boolean mEditCapsuleShown = false;
    private int mPlainPaddingStart;
    private int mPlainPaddingEnd;
    @Nullable
    private Typeface mFixedTypeface;

    public FolderNameEditText(Context context) {
        super(context);
    }

    public FolderNameEditText(Context context, AttributeSet attrs) {
        // ctor chaining breaks the touch handling
        super(context, attrs);
    }

    public FolderNameEditText(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        InputConnection con = super.onCreateInputConnection(outAttrs);
        FolderNameEditTextInputConnection connectionWrapper =
                new FolderNameEditTextInputConnection(con, true);
        return connectionWrapper;
    }

    /**
     * Send strings in @param suggestList to the IME to show up as suggestions.
     */
    public void displayCompletions(List<String> suggestList) {
        int cnt = Math.min(suggestList.size(), FolderNameProvider.SUGGEST_MAX);
        CompletionInfo[] cInfo = new CompletionInfo[cnt];
        for (int i = 0; i < cnt; i++) {
            cInfo[i] = new CompletionInfo(i, i, suggestList.get(i));
        }
        // post it to future frame so that onSelectionChanged, onFocusChanged, all other
        // TextView flag change and IME animation has settled. Ideally, there should be IMM
        // callback to notify when the IME animation and state handling is finished.
        postDelayed(() -> getContext().getSystemService(InputMethodManager.class)
                .displayCompletions(this, cInfo), 40 /* 2~3 frame delay */);
    }

    /**
     * Within 's', the 'count' characters beginning at 'start' have just replaced
     * old text 'before'
     */
    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {
        String reason = "unknown";
        if (start == 0 && count == 0 && before > 0) {
            reason = "suggestion was rejected";
            mEnteredCompose = true;
        }
        if (DEBUG) {
            Log.d(TAG, "onTextChanged " + start + "," + before + "," + count
                    + ", " + reason);
        }
        updateClearButton();
    }

    @Override
    public void onCommitCompletion(CompletionInfo text) {
        setText(text.getText());
        setSelection(text.getText().length());
        mEnteredCompose = false;
    }

    protected void setEnteredCompose(boolean value) {
        mEnteredCompose = value;
    }

    private class FolderNameEditTextInputConnection extends InputConnectionWrapper {

        FolderNameEditTextInputConnection(InputConnection target, boolean mutable) {
            super(target, mutable);
        }

        @Override
        public boolean setComposingText(CharSequence cs, int newCursorPos) {
            mEnteredCompose = true;
            return super.setComposingText(cs, newCursorPos);
        }
    }

    @Override
    public void reset() {
        super.reset();
        if (isFocused()) {
            View nextFocus = focusSearch(View.FOCUS_DOWN);
            if (nextFocus != null) {
                nextFocus.requestFocus();
            }
        }
        hideKeyboard();
    }

    /**
     * LiLaunch: Feste Schrift für den Namen über dem Ordner. Lawnchairs FontManager setzt seine
     * Schrift asynchron und überschrieb sie beim Kaltstart, nach einem Konfigurationswechsel nicht
     * (Michelle 19.10.: mal Google Sans, mal fett) – jetzt gilt in jedem Zustand diese.
     */
    public void setFixedTypeface(@Nullable Typeface typeface) {
        mFixedTypeface = typeface;
        super.setTypeface(typeface);
    }

    @Override
    public void setTypeface(@Nullable Typeface typeface) {
        super.setTypeface(mFixedTypeface != null ? mFixedTypeface : typeface);
    }

    /**
     * LiLaunch: Beim Umbenennen steht der Name wie bei iOS 18 in einer Kapsel, am Ende ein ⊗,
     * das den Namen leert. Ohne Bearbeiten bleibt das Feld ohne Fläche.
     */
    public void setEditCapsuleShown(boolean shown) {
        if (shown == mEditCapsuleShown) {
            return;
        }
        mEditCapsuleShown = shown;
        if (shown) {
            mPlainPaddingStart = getPaddingStart();
            mPlainPaddingEnd = getPaddingEnd();
            GradientDrawable capsule = new GradientDrawable();
            capsule.setColor(ColorUtils.setAlphaComponent(Color.WHITE, 0x38));
            capsule.setCornerRadius(getHeight() > 0 ? getHeight() / 2f : 999f);
            setBackground(capsule);
            int size = getResources().getDimensionPixelSize(R.dimen.lilaunch_folder_title_clear_size);
            Drawable clear = getContext().getDrawable(R.drawable.lilaunch_ic_clear_field).mutate();
            clear.setBounds(0, 0, size, size);
            setCompoundDrawablesRelative(null, null, clear, null);
            updateClearButton();
            int pad = getResources().getDimensionPixelSize(R.dimen.lilaunch_folder_title_edit_padding);
            // Links so viel Platz wie rechts das ⊗ braucht, damit der Name mittig bleibt
            setPaddingRelative(pad + size, getPaddingTop(), pad, getPaddingBottom());
        } else {
            setBackground(null);
            setCompoundDrawablesRelative(null, null, null, null);
            setPaddingRelative(mPlainPaddingStart, getPaddingTop(), mPlainPaddingEnd,
                    getPaddingBottom());
        }
    }

    /** Das ⊗ zeigt sich nur, wenn es etwas zu leeren gibt; sein Platz bleibt, damit der Name nicht springt. */
    private void updateClearButton() {
        Drawable clear = getCompoundDrawablesRelative()[2];
        if (clear != null) {
            clear.setAlpha(length() > 0 ? 0xFF : 0);
        }
    }

    private boolean isOverClearButton(MotionEvent event) {
        Drawable clear = getCompoundDrawablesRelative()[2];
        if (!mEditCapsuleShown || clear == null || length() == 0) {
            return false;
        }
        // Treffer großzügiger als das Zeichen: bis Feldhöhe vom Ende
        int area = Math.max(getHeight(), clear.getBounds().width() + getPaddingEnd() * 2);
        return getLayoutDirection() == LAYOUT_DIRECTION_RTL
                ? event.getX() <= area
                : event.getX() >= getWidth() - area;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (PreferenceCacheExtensionsKt.firstCached(mPreferenceManager2.getLockHomeScreen())) return true;
        if (isOverClearButton(event)) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                setText("");
            }
            return true;
        }
        return super.onTouchEvent(event);
    }
}
