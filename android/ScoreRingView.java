package in.stocksathi.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

final class ScoreRingView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ringBounds = new RectF();
    private int score = 0;
    private float shownScore = 0f;
    private int ringColor = UiKit.BRAND;
    private ValueAnimator animator;

    ScoreRingView(Context context) {
        super(context);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    void setScore(int score, String verdict) {
        this.score = Math.max(0, Math.min(100, score));
        this.ringColor = UiKit.verdictColor(verdict);
        setContentDescription("Score " + this.score + " out of 100");
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(shownScore, this.score);
        animator.setDuration(700);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            shownScore = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = UiKit.dp(getContext(), 60);
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float height = getHeight();
        float cx = width / 2f;
        float cy = height / 2f;
        float stroke = UiKit.dp(getContext(), 5);
        float pad = stroke / 2f + UiKit.dp(getContext(), 1);
        float radius = Math.min(width, height) / 2f - pad;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(0xFF223055);
        canvas.drawCircle(cx, cy, radius, paint);

        ringBounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
        paint.setColor(ringColor);
        float sweep = 360f * shownScore / 100f;
        canvas.drawArc(ringBounds, -90f, sweep <= 0f ? 0.1f : sweep, false, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(UiKit.INK);
        paint.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(UiKit.dp(getContext(), 17));
        float scoreBaseline = cy + UiKit.dp(getContext(), 3);
        canvas.drawText(String.valueOf(Math.round(shownScore)), cx, scoreBaseline, paint);

        paint.setColor(UiKit.MUTED);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        paint.setTextSize(UiKit.dp(getContext(), 8));
        canvas.drawText("/100", cx, cy + UiKit.dp(getContext(), 13), paint);
    }
}
