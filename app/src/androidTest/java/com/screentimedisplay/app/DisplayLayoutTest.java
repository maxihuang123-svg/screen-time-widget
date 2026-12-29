package com.screentimedisplay.app;

import android.content.Context;
import android.content.res.Configuration;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Layout-only QA: no permission grants, preference writes or service mutations. */
@RunWith(AndroidJUnit4.class)
public class DisplayLayoutTest {
    private Context context(float font, int night) {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.fontScale = font; config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
        return app.createConfigurationContext(config);
    }
    private UsageRepository.Snapshot sample() {
        return new UsageRepository.Snapshot(true, "", 86340000, System.currentTimeMillis(), Arrays.asList(
                new UsageRepository.AppTime("A very long application name that must truncate", "missing.test.app", 7200000),
                new UsageRepository.AppTime("Second app", "missing.test.app2", 3600000),
                new UsageRepository.AppTime("Third app", "missing.test.app3", 1800000)));
    }
    private View widget(Context context, int width, int height) {
        View v = DisplayViews.widget(context, sample(), width, height).apply(context, new FrameLayout(context));
        float density = context.getResources().getDisplayMetrics().density;
        int w = Math.round(width * density), h = Math.round(height * density);
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h); return v;
    }
    @Test public void compactWidgetKeepsFullDayTotalAndFitsFooter() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (int mode : new int[]{Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES})
                for (float scale : new float[]{1f, 1.3f}) {
                    View v = widget(context(scale, mode), 180, 120);
                    TextView total = v.findViewById(R.id.widget_total);
                    assertEquals("23h 59m", total.getText().toString());
                    assertEquals("Total clipped at font scale " + scale, 0, total.getLayout().getEllipsisCount(0));
                    View footer = v.findViewById(R.id.widget_footer);
                    if (footer.getVisibility() == View.VISIBLE) assertTrue(footer.getBottom() <= v.getHeight() - v.getPaddingBottom());
                }
        });
    }
    @Test public void regularWidgetFitsRowsAndDurationsWithLargerText() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (int mode : new int[]{Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES})
                for (float scale : new float[]{1f, 1.3f, 1.8f}) {
                    View v = widget(context(scale, mode), 320, 220);
                    TextView total = v.findViewById(R.id.widget_total);
                    assertEquals(0, total.getLayout().getEllipsisCount(0));
                    View apps = v.findViewById(R.id.widget_apps), footer = v.findViewById(R.id.widget_footer);
                    assertTrue("Apps overlap footer at " + scale, apps.getBottom() <= footer.getTop());
                    assertTrue(footer.getBottom() <= v.getHeight() - v.getPaddingBottom());
                    TextView time = v.findViewById(R.id.widget_time_1);
                    assertEquals(0, time.getLayout().getEllipsisCount(0));
                }
        });
    }
    @Test public void notificationPrivacyAndUnavailableStatesRender() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context c = context(1f, Configuration.UI_MODE_NIGHT_NO);
            View hidden = DisplayViews.notification(c, sample(), true, false).apply(c, new FrameLayout(c));
            assertEquals(View.GONE, hidden.findViewById(R.id.notification_apps).getVisibility());
            View shown = DisplayViews.notification(c, sample(), true, true).apply(c, new FrameLayout(c));
            assertEquals(View.VISIBLE, shown.findViewById(R.id.notification_row_3).getVisibility());
            UsageRepository.Snapshot missing = new UsageRepository.Snapshot(false, "Allow usage access", 0, System.currentTimeMillis(), Collections.emptyList());
            View empty = DisplayViews.notification(c, missing, true, true).apply(c, new FrameLayout(c));
            assertEquals("Unavailable", ((TextView) empty.findViewById(R.id.notification_total)).getText().toString());
            assertEquals("Allow usage access", ((TextView) empty.findViewById(R.id.notification_status)).getText().toString());
            assertEquals(View.GONE, empty.findViewById(R.id.notification_apps).getVisibility());
        });
    }
}
