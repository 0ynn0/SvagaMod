package tv.retwitch.mod;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Round reward controls. Center the actual path bounds, independent of font metrics. */
final class RewardIcon extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path star = new Path();
    private final boolean close;
    private float radius;

    RewardIcon(Context context, boolean close) {
        super(context);
        this.close = close;
        setFocusable(true);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override public CharSequence getAccessibilityClassName() { return "android.widget.Button"; }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        radius = Math.min(w,h)*0.35f;
        if (close) return;
        star.rewind();
        // The bottom tips extend cos(36°) of the top tip's distance from the origin.
        float outer = radius*0.68f;
        float centerY = h/2f + outer*(1f-(float)Math.cos(Math.PI/5))/2f;
        for (int i=0;i<10;i++) {
            double angle = (i-2.5)*Math.PI/5;
            float r = i%2==0 ? outer : radius*0.33f;
            float x = w/2f+(float)Math.cos(angle)*r, y = centerY+(float)Math.sin(angle)*r;
            if (i==0) star.moveTo(x,y);
            else star.lineTo(x,y);
        }
        star.close();
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float x=getWidth()/2f, y=getHeight()/2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(isPressed() || isFocused() ? 0xFF53535F : 0xB0101014);
        canvas.drawCircle(x,y,radius,paint);
        paint.setColor(!close && isSelected() ? 0xFFFFDA64 : 0xFFFFFFFF);
        paint.setStrokeWidth(radius*0.13f);
        if (close) {
            float d=radius*0.38f;
            canvas.drawLine(x-d,y-d,x+d,y+d,paint);
            canvas.drawLine(x-d,y+d,x+d,y-d,paint);
        } else {
            paint.setStyle(isSelected() ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
            canvas.drawPath(star,paint);
        }
    }
}
