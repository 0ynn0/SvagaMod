package tv.retwitch.mod;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Keep the full touch target while moving only the star towards the top end corner. */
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
        updateStar(w,h);
    }

    @Override public void onRtlPropertiesChanged(int direction) {
        super.onRtlPropertiesChanged(direction);
        updateStar(getWidth(), getHeight());
    }

    private void updateStar(int w,int h) {
        if (close || w==0 || h==0) return;
        star.rewind();
        // The bottom tips extend cos(36°) of the top tip's distance from the origin.
        float outer = radius*0.68f;
        float inset = Math.min(w,h)/8f;
        float centerX = w/2f + (getLayoutDirection()==LAYOUT_DIRECTION_RTL ? -inset : inset);
        float centerY = h/2f - inset + outer*(1f-(float)Math.cos(Math.PI/5))/2f;
        for (int i=0;i<10;i++) {
            double angle = (i-2.5)*Math.PI/5;
            float r = i%2==0 ? outer : radius*0.33f;
            float x = centerX+(float)Math.cos(angle)*r, y = centerY+(float)Math.sin(angle)*r;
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
        boolean active = isPressed() || isFocused();
        if (close) {
            float x=getWidth()/2f, y=getHeight()/2f, d=radius*0.38f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(active ? 0xFF53535F : 0xB0101014);
            canvas.drawCircle(x,y,radius,paint);
            paint.setColor(0xFFFFFFFF);
            paint.setStrokeWidth(radius*0.13f);
            canvas.drawLine(x-d,y-d,x+d,y+d,paint);
            canvas.drawLine(x-d,y+d,x+d,y-d,paint);
            return;
        }

        paint.setStyle(isSelected() ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        paint.setColor(isSelected() ? 0xFFFFDA64 : 0xFFFFFFFF);
        paint.setStrokeWidth(radius*(active ? 0.19f : 0.13f));
        canvas.drawPath(star,paint);
    }
}
