package com.foto.widget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class ConfigActivity extends Activity {

    static final int REQ_PICK = 1;
    static final int MAX_PHOTOS = 30;
    static final int MAX_SIDE = 1280;

    int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setResult(RESULT_CANCELED);
        widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID);

        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            // открыли как обычное приложение: просто объясняем, что делать
            showText("Фото-виджет\n\nДобавь виджет «Фото-виджет» на рабочий стол "
                    + "(долгий тап по рабочему столу → Виджеты) и выбери свои фото из галереи.\n\n"
                    + "Тап по виджету — следующее фото.");
            return;
        }
        if (b == null) pick();
    }

    void showText(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(18);
        t.setGravity(Gravity.CENTER);
        t.setPadding(48, 48, 48, 48);
        setContentView(t);
    }

    void pick() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(Intent.createChooser(i, "Выбери фото для виджета"), REQ_PICK);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null) {
            finish();
            return;
        }
        final List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int k = 0; k < clip.getItemCount() && uris.size() < MAX_PHOTOS; k++) {
                uris.add(clip.getItemAt(k).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            finish();
            return;
        }

        showText("Сохраняю фото…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int saved = saveAll(uris);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (saved == 0) {
                            Toast.makeText(ConfigActivity.this,
                                    "Не получилось загрузить фото", Toast.LENGTH_LONG).show();
                            finish();
                            return;
                        }
                        getSharedPreferences(PhotoWidget.PREFS, MODE_PRIVATE)
                                .edit().putInt("i" + widgetId, 0).apply();
                        PhotoWidget.render(ConfigActivity.this,
                                AppWidgetManager.getInstance(ConfigActivity.this),
                                widgetId, false);
                        Intent result = new Intent();
                        result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
                        setResult(RESULT_OK, result);
                        finish();
                    }
                });
            }
        }).start();
    }

    int saveAll(List<Uri> uris) {
        File d = PhotoWidget.dir(this, widgetId);
        File[] old = d.listFiles();
        if (old != null) for (File f : old) f.delete();
        d.mkdirs();

        int n = 0;
        for (Uri u : uris) {
            Bitmap bmp = load(u);
            if (bmp == null) continue;
            try (FileOutputStream out = new FileOutputStream(
                    new File(d, String.format("%04d.jpg", n)))) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out);
                n++;
            } catch (Exception ignored) {
            }
            bmp.recycle();
        }
        return n;
    }

    Bitmap load(Uri u) {
        try {
            // размеры
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(u)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2;

            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(u)) {
                b = BitmapFactory.decodeStream(in, null, o2);
            }
            if (b == null) return null;

            // поворот по EXIF (чтобы фото не лежали на боку)
            int deg = 0;
            try (InputStream in = getContentResolver().openInputStream(u)) {
                ExifInterface e = new ExifInterface(in);
                int ori = e.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL);
                if (ori == ExifInterface.ORIENTATION_ROTATE_90) deg = 90;
                else if (ori == ExifInterface.ORIENTATION_ROTATE_180) deg = 180;
                else if (ori == ExifInterface.ORIENTATION_ROTATE_270) deg = 270;
            } catch (Exception ignored) {
            }

            // уменьшаем до MAX_SIDE по длинной стороне
            int big = Math.max(b.getWidth(), b.getHeight());
            if (big > MAX_SIDE) {
                float k = (float) MAX_SIDE / big;
                Bitmap s = Bitmap.createScaledBitmap(b,
                        Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
                if (s != b) b.recycle();
                b = s;
            }
            if (deg != 0) {
                Matrix m = new Matrix();
                m.postRotate(deg);
                Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
                if (r != b) b.recycle();
                b = r;
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }
}
