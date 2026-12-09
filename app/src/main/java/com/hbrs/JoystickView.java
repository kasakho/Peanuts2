package com.hbrs;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

public class JoystickView extends View {

    //test git 1 2 3 4

    public interface OnMoveListener {
        void onMove(int angle, int strength);
    }

    private Paint outerPaint;
    private Paint innerPaint;

    private float centerX;
    private float centerY;
    private float baseRadius;
    private float hatRadius;

    private float touchX;
    private float touchY;

    private OnMoveListener moveListener;

    public JoystickView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public JoystickView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        outerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        outerPaint.setColor(Color.LTGRAY);
        outerPaint.setStyle(Paint.Style.FILL);

        innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerPaint.setColor(Color.parseColor("#3F51B5"));
        innerPaint.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        centerX = w / 2f;
        centerY = h / 2f;
        float minDimension = Math.min(w, h);
        baseRadius = minDimension / 3f;
        hatRadius = minDimension / 6f;
        touchX = centerX;
        touchY = centerY;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        // Basiskreis
        canvas.drawCircle(centerX, centerY, baseRadius, outerPaint);
        // Beweglicher Stick
        canvas.drawCircle(touchX, touchY, hatRadius, innerPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - centerX;
                float dy = event.getY() - centerY;
                float displacement = (float) Math.sqrt(dx * dx + dy * dy);

                if (displacement < baseRadius) {
                    touchX = event.getX();
                    touchY = event.getY();
                } else {
                    float ratio = baseRadius / displacement;
                    touchX = centerX + dx * ratio;
                    touchY = centerY + dy * ratio;
                }

                invalidate();
                notifyListener(dx, dy, displacement);
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touchX = centerX;
                touchY = centerY;
                invalidate();
                if (moveListener != null) {
                    moveListener.onMove(0, 0);
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void notifyListener(float dx, float dy, float displacement) {
        if (moveListener == null) return;

        // Winkel berechnen (0°-360°: 0° = Rechts, 90° = Oben, 180° = Links, 270° = Unten)
        double angleRad = Math.atan2(-dy, dx);
        int angleDeg = (int) Math.toDegrees(angleRad);
        if (angleDeg < 0) {
            angleDeg += 360;
        }

        // Auslenkung in Prozent (0 bis 100)
        int strength = (int) Math.min(100, (displacement / baseRadius) * 100);

        moveListener.onMove(angleDeg, strength);
    }

    public void setOnMoveListener(OnMoveListener listener) {
        this.moveListener = listener;
    }
}