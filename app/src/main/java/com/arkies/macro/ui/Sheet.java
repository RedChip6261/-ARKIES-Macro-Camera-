package com.arkies.macro.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.arkies.macro.R;

/** Rounded bottom sheet used for every menu, so no grey system dialog breaks the camera UI. */
public final class Sheet {
    public interface Picker {
        void onPick(int index);
    }

    private Sheet() {}

    public static Dialog show(Context context, String title, String subtitle, String[] labels,
                              int[] icons, String[] values, int selected, Picker picker) {
        final Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Ui kit = new Ui(context);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Ui.SURFACE);
        float radius = 24 * context.getResources().getDisplayMetrics().density;
        background.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
        content.setBackground(background);
        content.setPadding(kit.dp(18), kit.dp(10), kit.dp(18), kit.dp(20));

        View grabber = new View(context);
        GradientDrawable grabShape = kit.shape(0x33ffffff, 3f);
        grabber.setBackground(grabShape);
        LinearLayout.LayoutParams grabLp = new LinearLayout.LayoutParams(kit.dp(38), kit.dp(4));
        grabLp.gravity = Gravity.CENTER_HORIZONTAL;
        grabLp.bottomMargin = kit.dp(10);
        content.addView(grabber, grabLp);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = kit.text(title, 15, Ui.TEXT, android.graphics.Typeface.BOLD);
        titles.addView(titleView);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = kit.text(subtitle, 11, Ui.DIM, android.graphics.Typeface.NORMAL);
            sub.setPadding(0, kit.dp(3), 0, 0);
            titles.addView(sub);
        }
        header.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        ImageView close = kit.iconButton(R.drawable.ic_close, 30, Ui.DIM);
        close.setContentDescription("Close");
        close.setOnClickListener(v -> dialog.dismiss());
        header.addView(close, new LinearLayout.LayoutParams(kit.dp(30), kit.dp(30)));

        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        headerLp.bottomMargin = kit.dp(12);
        content.addView(header, headerLp);

        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(kit.dp(12), kit.dp(12), kit.dp(12), kit.dp(12));
            RippleDrawable ripple = new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                    kit.shape(0x00000000, 14f), null);
            row.setBackground(ripple);
            row.setClickable(true);

            ImageView icon = kit.iconView(icons != null && i < icons.length && icons[i] != 0
                    ? icons[i] : R.drawable.ic_info, Ui.DIM);
            row.addView(icon, new LinearLayout.LayoutParams(kit.dp(21), kit.dp(21)));

            TextView label = kit.text(labels[i], 13.5f, Ui.TEXT, android.graphics.Typeface.NORMAL);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            labelLp.leftMargin = kit.dp(14);
            row.addView(label, labelLp);

            if (values != null && i < values.length && values[i] != null && !values[i].isEmpty()) {
                TextView value = kit.text(values[i], 12, Ui.DIM, android.graphics.Typeface.NORMAL);
                value.setLetterSpacing(0.04f);
                row.addView(value);
            }
            if (i == selected) {
                ImageView mark = kit.iconView(R.drawable.ic_check, Ui.ACCENT);
                LinearLayout.LayoutParams markLp = new LinearLayout.LayoutParams(kit.dp(18), kit.dp(18));
                markLp.leftMargin = kit.dp(10);
                row.addView(mark, markLp);
            }

            row.setOnClickListener(v -> {
                dialog.dismiss();
                if (picker != null) picker.onPick(index);
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, kit.dp(50));
            rowLp.bottomMargin = kit.dp(2);
            list.addView(row, rowLp);
        }

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(scroll);

        dialog.setContentView(content);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.dimAmount = 0.55f;
            window.setAttributes(attributes);
            window.setGravity(Gravity.BOTTOM);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
        return dialog;
    }

    public static Dialog showSingle(Context context, String title, String subtitle,
                                    String[] labels, int selected, Picker picker) {
        int[] icons = new int[labels.length];
        for (int i = 0; i < icons.length; i++) icons[i] = R.drawable.ic_check;
        return show(context, title, subtitle, labels, icons, null, selected, picker);
    }
}
