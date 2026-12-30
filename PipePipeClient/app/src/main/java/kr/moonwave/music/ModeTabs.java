package kr.moonwave.music;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.schabi.newpipe.R;

/** Shared navigation outside scrolling content. The whole half, including the margins, is tappable. */
public final class ModeTabs extends LinearLayout {
    private static final int DARK = 0xff101818;
    private static final int MINT = 0xffa4f5ce;
    private final Button music;
    private final Button video;

    public ModeTabs(final Context context, final AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        setBaselineAligned(false);
        setBackgroundColor(DARK);
        if (getId() == NO_ID) setId(R.id.hy_mode_tabs);
        music = tab(R.string.hy_music_label);
        video = tab(R.string.hy_video_label);
    }

    private int dp(final int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private Button tab(final int label) {
        final Button button = new Button(getContext());
        button.setStateListAnimator(null);
        button.setBackgroundTintList(null);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(16);
        button.setSingleLine();
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setFocusable(true);
        addView(button, new LayoutParams(0, dp(60), 1f));
        return button;
    }

    private void bindTab(final Button tab, final boolean active, final Runnable action) {
        tab.setSelected(active);
        tab.setTypeface(Typeface.DEFAULT, active ? Typeface.BOLD : Typeface.NORMAL);
        tab.setTextColor(active ? DARK : MINT);
        final GradientDrawable chip = new GradientDrawable();
        chip.setColor(active ? MINT : DARK);
        chip.setCornerRadius(dp(18));
        tab.setBackground(new RippleDrawable(
                ColorStateList.valueOf(active ? 0x26000000 : 0x35a4f5ce),
                new InsetDrawable(chip, dp(8), dp(6), dp(8), dp(6)), null));
        tab.setPadding(0, 0, 0, 0);
        tab.setOnClickListener(ignored -> action.run());
    }

    public void bind(final boolean showingVideo, final Runnable onMusic, final Runnable onVideo) {
        bindTab(music, !showingVideo, onMusic);
        bindTab(video, showingVideo, onVideo);
        if (showingVideo) {
            // The music screen already applies these insets to its root.
            ViewCompat.setOnApplyWindowInsetsListener(this, (bar, insets) -> {
                final var safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                        | WindowInsetsCompat.Type.displayCutout());
                bar.setPadding(safe.left, safe.top, safe.right, 0);
                return insets;
            });
            ViewCompat.requestApplyInsets(this);
        }
    }

    public static void setFullscreen(final View decor, final boolean fullscreen) {
        final View tabs = decor.findViewById(R.id.hy_mode_tabs);
        if (tabs == null) return;
        final int visibility = fullscreen ? GONE : VISIBLE;
        if (tabs.getVisibility() != visibility) {
            tabs.setVisibility(visibility);
            if (!fullscreen) ViewCompat.requestApplyInsets(tabs);
        }
    }
}
