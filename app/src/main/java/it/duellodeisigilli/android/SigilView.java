package it.duellodeisigilli.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

final class SigilView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private Shader glow;

    SigilView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        float radius = Math.min(width, height) * 0.455f;
        glow = radius > 0 ? new RadialGradient(width / 2f, height / 2f, radius * 1.15f,
                new int[]{0xff483251, 0xff261d34, Palette.BACKGROUND},
                new float[]{0, 0.54f, 1}, Shader.TileMode.CLAMP) : null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float x = getWidth() / 2f;
        float y = getHeight() / 2f;
        float radius = Math.min(x, y) * 0.91f;
        if (radius <= 0) {
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(glow);
        canvas.drawCircle(x, y, radius * 1.15f, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, radius * 0.009f));
        paint.setColor(0xff786080);
        canvas.drawCircle(x, y, radius * 0.90f, paint);
        canvas.drawCircle(x, y, radius * 0.83f, paint);
        for (int i = 0; i < 32; i++) {
            canvas.save();
            canvas.rotate(i * 11.25f, x, y);
            canvas.drawLine(x, y - radius * 0.87f, x, y - radius * 0.92f, paint);
            canvas.restore();
        }
        paint.setColor(0xffb39083);
        diamond(canvas, x, y, radius * 0.74f, radius * 0.74f);
        paint.setColor(Palette.AMBER);
        paint.setStrokeWidth(radius * 0.021f);
        diamond(canvas, x, y, radius * 0.37f, radius * 0.63f);
        diamond(canvas, x, y, radius * 0.24f, radius * 0.42f);
        paint.setStyle(Paint.Style.FILL);
        diamond(canvas, x, y, radius * 0.12f, radius * 0.22f);
        paint.setColor(Palette.JADE);
        diamond(canvas, x - radius * 0.89f, y, radius * 0.052f, radius * 0.085f);
        diamond(canvas, x + radius * 0.89f, y, radius * 0.052f, radius * 0.085f);
    }

    private void diamond(Canvas canvas, float x, float y, float width, float height) {
        path.reset();
        path.moveTo(x, y - height);
        path.lineTo(x + width, y);
        path.lineTo(x, y + height);
        path.lineTo(x - width, y);
        path.close();
        canvas.drawPath(path, paint);
    }
}
