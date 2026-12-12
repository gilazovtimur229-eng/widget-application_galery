package com.foto.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.widget.RemoteViews;

import java.io.File;
import java.util.Arrays;

public class PhotoWidget extends AppWidgetProvider {

    static final String ACTION_NEXT = "com.foto.widget.NEXT";
    static final String PREFS = "w";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        // системный таймер (раз в ~30 минут): меняем фото на следующее
        for (int id : ids) render(c, m, id, true);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        if (ACTION_NEXT.equals(i.getAction())) {
            int id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                render(c, AppWidgetManager.getInstance(c), id, true);
            }
        }
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor e = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        for (int id : ids) {
            File[] files = dir(c, id).listFiles();
            if (files != null) for (File f : files) f.delete();
            dir(c, id).delete();
            e.remove("i" + id);
        }
        e.apply();
    }

    static File dir(Context c, int id) {
        return new File(c.getFilesDir(), "w" + id);
    }

    static void render(Context c, AppWidgetManager m, int id, boolean advance) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        File[] files = dir(c, id).listFiles();
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget);

        Bitmap bmp = null;
        if (files != null && files.length > 0) {
            Arrays.sort(files);
            int idx = p.getInt("i" + id, 0);
            if (advance) idx = idx + 1;
            idx = ((idx % files.length) + files.length) % files.length;
            p.edit().putInt("i" + id, idx).apply();
            bmp = BitmapFactory.decodeFile(files[idx].getAbsolutePath());
        }

        PendingIntent click;
        if (bmp != null) {
            rv.setImageViewBitmap(R.id.img, bmp);
            rv.setViewVisibility(R.id.img, View.VISIBLE);
            rv.setViewVisibility(R.id.hint, View.GONE);
            Intent next = new Intent(c, PhotoWidget.class);
            next.setAction(ACTION_NEXT);
            next.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            click = PendingIntent.getBroadcast(c, id, next,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        } else {
            rv.setViewVisibility(R.id.img, View.GONE);
            rv.setViewVisibility(R.id.hint, View.VISIBLE);
            Intent cfg = new Intent(c, ConfigActivity.class);
            cfg.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            cfg.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            click = PendingIntent.getActivity(c, id, cfg,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }
        rv.setOnClickPendingIntent(R.id.root, click);
        m.updateAppWidget(id, rv);
    }
}
