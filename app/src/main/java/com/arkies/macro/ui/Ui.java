package com.arkies.macro.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Design tokens, icons and view factories for the ARKIES interface. */
public final class Ui {
    public static final int BG = 0xff07080b;
    public static final int SURFACE = 0xff12141a;
    public static final int SURFACE_HIGH = 0xff1e222a;
    public static final int STROKE = 0x1fffffff;
    public static final int TEXT = 0xfff3f6f8;
    public static final int DIM = 0xff8b939c;
    public static final int ACCENT = 0xff6fe3b4;
    public static final int MACRO = 0xffffc46b;
    public static final int WARN = 0xffff7a7a;
    public static final int ON_ACCENT = 0xff08120d;

    private final Context context;
    private final float density;

    public Ui(Context context) {
        this.context = context.getApplicationContext();
        this.density = this.context.getResources().getDisplayMetrics().density;
    }

    public int dp(float value) {
        return Math.round(value * density);
    }

    public TextView text(String value, float sizeSp, int color, int style) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif-medium", style));
        view.setIncludeFontPadding(false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    public TextView pill(String value, float sizeSp, int textColor, int fill) {
        TextView view = text(value, sizeSp, textColor, Typeface.NORMAL);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(13), dp(8), dp(13), dp(8));
        view.setBackground(shape(fill, 18f));
        view.setLetterSpacing(0.06f);
        return view;
    }

    public GradientDrawable shape(int fill, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    public GradientDrawable shapeStroke(int fill, float radiusDp, int strokePx, int strokeColor) {
        GradientDrawable drawable = shape(fill, radiusDp);
        drawable.setStroke(strokePx, strokeColor);
        return drawable;
    }

    public GradientDrawable circle(int fill, int strokePx, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(fill);
        if (strokePx > 0) drawable.setStroke(strokePx, strokeColor);
        return drawable;
    }

    public GradientDrawable bottomShade() {
        return new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xff07080b, 0xf207080b, 0x0007080b});
    }

    public GradientDrawable topShade() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xe607080b, 0x0007080b});
    }

    /** Tinted icon drawable, sized by the caller. */
    public Drawable icon(int res, int tint) {
        Drawable drawable = context.getDrawable(res);
        if (drawable == null) return null;
        drawable = drawable.mutate();
        drawable.setTint(tint);
        return drawable;
    }

    public ImageView iconView(int res, int tint) {
        ImageView view = new ImageView(context);
        view.setImageDrawable(icon(res, tint));
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setClickable(false);
        return view;
    }

    /** Round tap target with a bookmark-style icon inside. */
    public ImageView iconButton(int res, float sizeDp, int tint) {
        ImageView view = iconView(res, tint);
        int pad = dp(sizeDp * 0.25f);
        view.setPadding(pad, pad, pad, pad);
        view.setBackground(circle(0x14ffffff, Math.max(1, dp(0.7f)), 0x24ffffff));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    public RippleDrawable ripple(int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), null, null);
    }

    public void styleChip(TextView chip, boolean selected, int accent) {
        chip.setTextColor(selected ? ON_ACCENT : TEXT);
        chip.setBackground(shape(selected ? accent : 0x1affffff, 16f));
    }

    public LinearLayout row(int gravity) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(gravity);
        return layout;
    }

    public LinearLayout column(int gravity) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(gravity);
        return layout;
    }

    public View spacer(int widthPx, int heightPx) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(widthPx, heightPx));
        return view;
    }

    public static LinearLayout.LayoutParams lp(int width, int height, float weight) {
        return new LinearLayout.LayoutParams(width, height, weight);
    }
}
