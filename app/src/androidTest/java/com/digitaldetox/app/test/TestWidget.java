package com.digitaldetox.app.test;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.SizeF;
import android.widget.RemoteViews;
import java.util.ArrayList;

public class TestWidget extends AppWidgetProvider {
    public static class Both extends TestWidget {}
    public static class Horizontal extends TestWidget {}
    public static class Configured extends TestWidget {}
    public static class Missing extends TestWidget {}
    public static class Scrolling extends TestWidget {}

    private static final String TAP = "com.digitaldetox.app.test.TAP";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) render(context, manager, id, manager.getAppWidgetOptions(id));
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        render(context, manager, id, options);
    }

    private void render(Context context, AppWidgetManager manager, int id, Bundle options) {
        String pkg = context.getPackageName();
        boolean scrolling = this instanceof Scrolling;
        RemoteViews views = new RemoteViews(pkg, scrolling ? R.layout.widget_list : R.layout.widget_text);
        ArrayList<SizeF> sizes = options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF.class);
        views.setContentDescription(R.id.widget_text, "sizes:" + sizes);
        if (scrolling) {
            int count = context.getSharedPreferences("taps", 0).getInt(String.valueOf(id), 0);
            views.setTextViewText(R.id.widget_text, "Taps " + count);
            Intent intent = new Intent(context, Scrolling.class).setAction(TAP)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            views.setOnClickPendingIntent(R.id.widget_text,
                PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_IMMUTABLE));
            RemoteViews.RemoteCollectionItems.Builder items = new RemoteViews.RemoteCollectionItems.Builder();
            for (int i = 0; i < 40; i++) {
                RemoteViews row = new RemoteViews(pkg, android.R.layout.simple_list_item_1);
                row.setTextViewText(android.R.id.text1, "Item " + i);
                items.addItem(i, row);
            }
            views.setRemoteAdapter(R.id.widget_list, items.setHasStableIds(true).build());
        } else {
            views.setTextViewText(R.id.widget_text, "Widget " + id);
        }
        manager.updateAppWidget(id, views);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if ("com.digitaldetox.app.test.REFRESH".equals(intent.getAction()) && this instanceof Both) {
            int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);
            boolean replace = intent.getBooleanExtra("replace", false);
            RemoteViews views = new RemoteViews(context.getPackageName(),
                replace ? R.layout.widget_replacement : R.layout.widget_text);
            views.setTextViewText(R.id.widget_text, replace ? "Replaced" : "Refreshed");
            AppWidgetManager.getInstance(context).updateAppWidget(id, views);
            return;
        }
        if (!TAP.equals(intent.getAction())) {
            super.onReceive(context, intent);
            return;
        }
        int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);
        String key = String.valueOf(id);
        SharedPreferences prefs = context.getSharedPreferences("taps", 0);
        int count = prefs.getInt(key, 0) + 1;
        prefs.edit().putInt(key, count).apply();
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_list);
        views.setTextViewText(R.id.widget_text, "Taps " + count);
        AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(id, views);
    }

    @Override
    public void onDeleted(Context context, int[] ids) {
        SharedPreferences.Editor editor = context.getSharedPreferences("taps", 0).edit();
        for (int id : ids) editor.remove(String.valueOf(id));
        editor.apply();
    }
}
