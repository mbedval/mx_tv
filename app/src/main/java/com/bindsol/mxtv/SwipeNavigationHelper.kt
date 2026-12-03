package com.bindsol.mxtv

import android.content.Context
import android.os.SystemClock
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Handles directional touch swipes and tap gestures for mobile/touchscreen devices
 * without interfering with horizontal chip scrolling, modal overlays, or action buttons.
 *
 * - Swipe Left / Right -> Category switching
 * - Swipe Up / Down -> Channel navigation
 * - Single Tap -> Toggle OSD / Wake from standby
 * - Double Tap -> Toggle video aspect mode (Fit / Fill)
 */
class SwipeNavigationHelper(
    context: Context,
    private val shouldIgnoreTouchStart: (MotionEvent) -> Boolean,
    private val onSwipePreview: (direction: SwipeDirection?, progress: Float) -> Unit,
    private val onSwipeCommit: (direction: SwipeDirection) -> Unit,
    private val onSingleTap: () -> Unit,
    private val onDoubleTap: () -> Unit,
    private val dispatchCancelToViews: (MotionEvent) -> Unit
) {

    enum class SwipeDirection {
        UP, DOWN, LEFT, RIGHT
    }

    private enum class Axis {
        NONE, HORIZONTAL, VERTICAL
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val swipeThresholdPx = DeviceUtils.dpToPx(context, 64).toFloat()
    private val minFlingDistancePx = DeviceUtils.dpToPx(context, 32).toFloat()
    private val minFlingVelocityPx = DeviceUtils.dpToPx(context, 280).toFloat()

    private var ignoredGesture = false
    private var isDragging = false
    private var committedThisGesture = false
    private var lockedAxis = Axis.NONE
    private var currentDirection: SwipeDirection? = null
    private var downX = 0f
    private var downY = 0f

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (!ignoredGesture && !isDragging) {
                    onSingleTap()
                    return true
                }
                return false
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!ignoredGesture && !isDragging) {
                    onDoubleTap()
                    return true
                }
                return false
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (ignoredGesture || committedThisGesture || e1 == null) return false

                val dx = e2.rawX - e1.rawX
                val dy = e2.rawY - e1.rawY

                val resolvedAxis = when (lockedAxis) {
                    Axis.HORIZONTAL -> Axis.HORIZONTAL
                    Axis.VERTICAL -> Axis.VERTICAL
                    Axis.NONE -> if (abs(dx) > abs(dy)) Axis.HORIZONTAL else Axis.VERTICAL
                }

                when (resolvedAxis) {
                    Axis.HORIZONTAL -> {
                        if (abs(dx) >= minFlingDistancePx && abs(velocityX) >= minFlingVelocityPx) {
                            val dir = if (dx < 0) SwipeDirection.LEFT else SwipeDirection.RIGHT
                            committedThisGesture = true
                            onSwipePreview(null, 0f)
                            onSwipeCommit(dir)
                            return true
                        }
                    }
                    Axis.VERTICAL -> {
                        if (abs(dy) >= minFlingDistancePx && abs(velocityY) >= minFlingVelocityPx) {
                            val dir = if (dy < 0) SwipeDirection.UP else SwipeDirection.DOWN
                            committedThisGesture = true
                            onSwipePreview(null, 0f)
                            onSwipeCommit(dir)
                            return true
                        }
                    }
                    Axis.NONE -> Unit
                }
                return false
            }
        }
    )

    /**
     * Processes touch events from Activity.dispatchTouchEvent.
     * Returns true if this helper consumed the event (e.g., during an active swipe drag).
     */
    fun handleDispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                ignoredGesture = shouldIgnoreTouchStart(event)
                isDragging = false
                committedThisGesture = false
                lockedAxis = Axis.NONE
                currentDirection = null
                downX = event.rawX
                downY = event.rawY

                if (!ignoredGesture) {
                    gestureDetector.onTouchEvent(event)
                }
                return false
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // Cancel single-finger swipe tracking on multi-touch
                if (isDragging) {
                    onSwipePreview(null, 0f)
                }
                ignoredGesture = true
                isDragging = false
                lockedAxis = Axis.NONE
                currentDirection = null
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (ignoredGesture) return false

                val dx = event.rawX - downX
                val dy = event.rawY - downY

                if (!isDragging) {
                    if (hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        isDragging = true
                        lockedAxis = if (abs(dx) > abs(dy)) Axis.HORIZONTAL else Axis.VERTICAL

                        // Cancel any child press state before taking over the drag
                        val now = SystemClock.uptimeMillis()
                        val cancelEvent = MotionEvent.obtain(
                            now, now, MotionEvent.ACTION_CANCEL, event.x, event.y, 0
                        )
                        dispatchCancelToViews(cancelEvent)
                        cancelEvent.recycle()
                    }
                }

                if (isDragging) {
                    gestureDetector.onTouchEvent(event)
                    val (dir, delta) = when (lockedAxis) {
                        Axis.HORIZONTAL -> {
                            val d = if (dx < 0) SwipeDirection.LEFT else SwipeDirection.RIGHT
                            d to abs(dx)
                        }
                        Axis.VERTICAL -> {
                            val d = if (dy < 0) SwipeDirection.UP else SwipeDirection.DOWN
                            d to abs(dy)
                        }
                        Axis.NONE -> null to 0f
                    }
                    currentDirection = dir
                    val progress = (delta / swipeThresholdPx).coerceIn(0f, 1f)
                    onSwipePreview(dir, progress)
                    return true
                }
                return false
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (ignoredGesture) {
                    ignoredGesture = false
                    return false
                }

                gestureDetector.onTouchEvent(event)

                val wasDragging = isDragging
                val direction = currentDirection
                val dx = event.rawX - downX
                val dy = event.rawY - downY

                if (wasDragging) {
                    onSwipePreview(null, 0f)
                    if (event.actionMasked == MotionEvent.ACTION_UP &&
                        !committedThisGesture &&
                        direction != null
                    ) {
                        val primaryDelta = if (lockedAxis == Axis.HORIZONTAL) abs(dx) else abs(dy)
                        if (primaryDelta >= swipeThresholdPx) {
                            committedThisGesture = true
                            onSwipeCommit(direction)
                        }
                    }
                }

                isDragging = false
                lockedAxis = Axis.NONE
                currentDirection = null
                return wasDragging
            }
        }
        return false
    }
}
