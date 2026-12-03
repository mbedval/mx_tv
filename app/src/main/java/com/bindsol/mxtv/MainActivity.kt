package com.bindsol.mxtv

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import com.bindsol.mxtv.data.Channel
import com.bindsol.mxtv.data.ChannelRepository
import com.bindsol.mxtv.databinding.ActivityMainBinding

@OptIn(UnstableApi::class)
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: ChannelRepository
    private var player: ExoPlayer? = null

    private var isTvDevice: Boolean = false
    private var isTouchEnabled: Boolean = false
    private var isZoomResizeMode: Boolean = false
    private var swipeNavigationHelper: SwipeNavigationHelper? = null

    // Streaming state (true = streaming active, false = streaming off / standby)
    private var isStreamingActive: Boolean = true

    // OSD timer
    private val osdHandler = Handler(Looper.getMainLooper())
    private val hideOsdRunnable = Runnable { hideOsd() }
    private var isOsdVisible: Boolean = false

    // Category HUD notification timer
    private val hudHandler = Handler(Looper.getMainLooper())
    private val hideHudRunnable = Runnable { hideCategoryHud() }

    // Back press timer for exit
    private var lastBackPressTime: Long = 0

    // Channel tuning debounce handler
    private val tuningHandler = Handler(Looper.getMainLooper())
    private var pendingPlayRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        isTvDevice = DeviceUtils.isTvDevice(this)
        isTouchEnabled = !isTvDevice || DeviceUtils.hasTouchscreen(this)

        // Lock landscape only on Android TV; mobile users can freely use portrait or landscape
        if (isTvDevice) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }

        // Keep screen on during playback
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        hideSystemUI()
        setupWindowInsets()

        repository = ChannelRepository(this).apply {
            onChannelsUpdated = {
                runOnUiThread {
                    populateCategoryChips()
                    populateGuideGrid()
                    populateChannelListGrid()
                    updateOsdInfo(showImmediately = false)
                }
            }
        }

        initViews()
        initBackNavigation()
        initTouchNavigation()
        applyDeviceAndOrientationLayout()
        initPlayer()

        // Load default list of channels and start playback
        loadDefaultChannels()
    }

    private fun initBackNavigation() {
        onBackPressedDispatcher.addCallback(
            this,
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    handleBackAction()
                }
            }
        )
    }

    private fun handleBackAction() {
        if (binding.channelListOverlay.visibility == View.VISIBLE) {
            hideChannelList()
            return
        }
        if (binding.categoryGuideOverlay.visibility == View.VISIBLE) {
            hideCategoryGuide()
            return
        }
        if (binding.categorySwitchHud.visibility == View.VISIBLE) {
            hideCategoryHud()
            return
        }
        if (isOsdVisible) {
            hideOsd(immediate = true)
            return
        }
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastBackPressTime < 2500) {
            finish()
        } else {
            lastBackPressTime = currentTime
            Toast.makeText(this, "Press BACK again to exit MX TV", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideSystemUI() {
        val controller = WindowInsetsControllerCompat(window, binding.root)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.osdOverlay) { view, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val basePad = getOsdBasePaddingPx()
            view.setPadding(
                basePad + cutout.left,
                basePad + cutout.top,
                basePad + cutout.right,
                basePad + cutout.bottom
            )
            insets
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.categoryGuideOverlay) { view, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val basePad = getModalOverlayPaddingPx()
            view.setPadding(
                basePad + cutout.left,
                basePad + cutout.top,
                basePad + cutout.right,
                basePad + cutout.bottom
            )
            insets
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.channelListOverlay) { view, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val basePad = getModalOverlayPaddingPx()
            view.setPadding(
                basePad + cutout.left,
                basePad + cutout.top,
                basePad + cutout.right,
                basePad + cutout.bottom
            )
            insets
        }
    }

    private fun getOsdBasePaddingPx(): Int {
        val dp = when {
            isTvDevice -> 28
            DeviceUtils.isLandscape(this) -> 18
            else -> 12
        }
        return DeviceUtils.dpToPx(this, dp)
    }

    private fun getModalOverlayPaddingPx(): Int {
        val dp = when {
            isTvDevice -> 40
            DeviceUtils.isLandscape(this) -> 20
            else -> 14
        }
        return DeviceUtils.dpToPx(this, dp)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hideSystemUI()
        applyDeviceAndOrientationLayout()
        populateGuideGrid()
        populateChannelListGrid()
        updateOsdInfo(showImmediately = false)
        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun initViews() {
        populateCategoryChips()
        populateGuideGrid()
        populateChannelListGrid()

        // Standby click for non-gesture air-mouse or accessibility clicks
        binding.standbyOverlay.setOnClickListener {
            if (!isStreamingActive) {
                turnOnStreaming()
            }
        }

        binding.categoryGuideOverlay.setOnClickListener {
            hideCategoryGuide()
        }
        // Prevent clicks inside the card from dismissing the overlay
        binding.guideCard.isClickable = true

        binding.channelListOverlay.setOnClickListener {
            hideChannelList()
        }
        binding.channelListCard.isClickable = true
        binding.btnCloseChannelList.setOnClickListener {
            hideChannelList()
        }

        binding.errorView.setOnClickListener {
            if (isTouchEnabled && isStreamingActive) {
                playCurrentChannel()
            }
        }

        // Mobile touch action bar controls
        binding.btnMobileChannels.setOnClickListener {
            showChannelList()
        }
        binding.btnMobileGuide.setOnClickListener {
            showCategoryGuide()
        }
        binding.btnMobileAspect.setOnClickListener {
            toggleResizeMode()
            showOsd()
        }
        binding.btnMobileRotate.setOnClickListener {
            toggleMobileOrientation()
            showOsd()
        }
        binding.btnMobilePower.setOnClickListener {
            turnOffStreaming()
        }
    }

    private fun initTouchNavigation() {
        if (!isTouchEnabled) {
            swipeNavigationHelper = null
            return
        }

        swipeNavigationHelper = SwipeNavigationHelper(
            context = this,
            shouldIgnoreTouchStart = { ev -> shouldIgnoreTouchForSwipe(ev) },
            onSwipePreview = { direction, progress -> updateSwipePreview(direction, progress) },
            onSwipeCommit = { direction -> handleSwipeCommit(direction) },
            onSingleTap = { handleSingleTap() },
            onDoubleTap = { handleDoubleTap() },
            dispatchCancelToViews = { cancelEvent -> super.dispatchTouchEvent(cancelEvent) }
        )
    }

    private fun shouldIgnoreTouchForSwipe(ev: MotionEvent): Boolean {
        if (binding.categoryGuideOverlay.visibility == View.VISIBLE ||
            binding.channelListOverlay.visibility == View.VISIBLE
        ) {
            return true
        }

        if (isOsdVisible) {
            if (isPointInsideView(ev.rawX, ev.rawY, binding.categoryScroll)) {
                return true
            }
            if (binding.mobileActionBar.visibility == View.VISIBLE &&
                isPointInsideView(ev.rawX, ev.rawY, binding.mobileActionBar)
            ) {
                return true
            }
        }

        if (binding.errorView.visibility == View.VISIBLE &&
            isPointInsideView(ev.rawX, ev.rawY, binding.errorView)
        ) {
            return true
        }

        return false
    }

    private fun isPointInsideView(rawX: Float, rawY: Float, view: View): Boolean {
        if (view.visibility != View.VISIBLE) return false
        val rect = Rect()
        view.getGlobalVisibleRect(rect)
        return rect.contains(rawX.toInt(), rawY.toInt())
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val helper = swipeNavigationHelper
        if (helper != null && helper.handleDispatchTouchEvent(ev)) {
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun updateSwipePreview(
        direction: SwipeNavigationHelper.SwipeDirection?,
        progress: Float
    ) {
        if (direction == null) {
            binding.swipePreviewPill.visibility = View.GONE
            return
        }

        val ready = progress >= 1f
        val accentColor = ContextCompat.getColor(
            this,
            if (ready) R.color.tv_accent else R.color.tv_text_secondary
        )
        binding.txtSwipePreviewLabel.setTextColor(accentColor)

        when (direction) {
            SwipeNavigationHelper.SwipeDirection.UP -> {
                val next = repository.peekChannel(1)
                binding.txtSwipePreviewLabel.text = "▲ NEXT CHANNEL"
                binding.txtSwipePreviewTitle.text = if (next != null) {
                    String.format("CH %02d • %s", next.first, next.second.name)
                } else {
                    "Next Channel"
                }
            }
            SwipeNavigationHelper.SwipeDirection.DOWN -> {
                val prev = repository.peekChannel(-1)
                binding.txtSwipePreviewLabel.text = "▼ PREVIOUS CHANNEL"
                binding.txtSwipePreviewTitle.text = if (prev != null) {
                    String.format("CH %02d • %s", prev.first, prev.second.name)
                } else {
                    "Previous Channel"
                }
            }
            SwipeNavigationHelper.SwipeDirection.LEFT -> {
                val nextCat = repository.peekCategory(1)
                val total = repository.categories.size
                binding.txtSwipePreviewLabel.text = if (nextCat != null) {
                    "NEXT CATEGORY [${nextCat.first}/$total] ▶"
                } else {
                    "NEXT CATEGORY ▶"
                }
                binding.txtSwipePreviewTitle.text = nextCat?.second?.name ?: ""
            }
            SwipeNavigationHelper.SwipeDirection.RIGHT -> {
                val prevCat = repository.peekCategory(-1)
                val total = repository.categories.size
                binding.txtSwipePreviewLabel.text = if (prevCat != null) {
                    "◀ PREV CATEGORY [${prevCat.first}/$total]"
                } else {
                    "◀ PREV CATEGORY"
                }
                binding.txtSwipePreviewTitle.text = prevCat?.second?.name ?: ""
            }
        }

        binding.swipePreviewPill.visibility = View.VISIBLE
        binding.swipePreviewPill.alpha = 0.72f + (0.28f * progress)
        val scale = 0.94f + (0.06f * progress)
        binding.swipePreviewPill.scaleX = scale
        binding.swipePreviewPill.scaleY = scale
    }

    private fun handleSwipeCommit(direction: SwipeNavigationHelper.SwipeDirection) {
        when (direction) {
            SwipeNavigationHelper.SwipeDirection.UP -> navigateChannel(offset = 1)
            SwipeNavigationHelper.SwipeDirection.DOWN -> navigateChannel(offset = -1)
            SwipeNavigationHelper.SwipeDirection.LEFT -> navigateCategory(offset = 1)
            SwipeNavigationHelper.SwipeDirection.RIGHT -> navigateCategory(offset = -1)
        }
    }

    private fun handleSingleTap() {
        if (!isStreamingActive || binding.standbyOverlay.visibility == View.VISIBLE) {
            turnOnStreaming()
            return
        }
        if (binding.categoryGuideOverlay.visibility == View.VISIBLE ||
            binding.channelListOverlay.visibility == View.VISIBLE
        ) {
            return
        }
        if (isOsdVisible) {
            hideOsd()
        } else {
            showOsd()
        }
    }

    private fun handleDoubleTap() {
        if (!isStreamingActive || isTvDevice) return
        toggleResizeMode()
        showOsd()
    }

    private fun toggleResizeMode() {
        isZoomResizeMode = !isZoomResizeMode
        binding.playerView.resizeMode = if (isZoomResizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        } else {
            AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        binding.btnMobileAspect.text = if (isZoomResizeMode) "⤡ Fill" else "⤢ Fit"
    }

    private fun toggleMobileOrientation() {
        if (isTvDevice) return
        requestedOrientation = if (DeviceUtils.isLandscape(this)) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun applyDeviceAndOrientationLayout() {
        val isLandscape = DeviceUtils.isLandscape(this)
        val isCompactMobile = !isTvDevice && !isLandscape

        // OSD padding
        val osdPad = getOsdBasePaddingPx()
        binding.osdOverlay.setPadding(osdPad, osdPad, osdPad, osdPad)

        // Show TV remote legend on TV, mobile action bar & gesture hint on touch devices
        binding.remoteLegendRow.visibility = if (isTvDevice) View.VISIBLE else View.GONE
        binding.mobileActionBar.visibility = if (isTouchEnabled) View.VISIBLE else View.GONE
        binding.txtMobileGestureHint.visibility = if (isTouchEnabled) View.VISIBLE else View.GONE
        binding.btnMobileRotate.visibility = if (!isTvDevice) View.VISIBLE else View.GONE

        // Keep channel banner uncluttered on narrow portrait phones
        binding.imgOsdLogo.visibility = if (isCompactMobile) View.GONE else View.VISIBLE

        val bannerPad = DeviceUtils.dpToPx(this, if (isCompactMobile) 12 else 16)
        binding.channelBanner.setPadding(bannerPad, bannerPad, bannerPad, bannerPad)

        // Modal overlays responsive padding and column counts
        val modalPad = getModalOverlayPaddingPx()
        binding.categoryGuideOverlay.setPadding(modalPad, modalPad, modalPad, modalPad)
        binding.channelListOverlay.setPadding(modalPad, modalPad, modalPad, modalPad)

        val cardPad = DeviceUtils.dpToPx(this, if (isTvDevice) 24 else 16)
        binding.guideCard.setPadding(cardPad, cardPad, cardPad, cardPad)
        binding.channelListCard.setPadding(cardPad, cardPad, cardPad, cardPad)

        binding.guideGridContainer.columnCount = if (isCompactMobile) 2 else 3
        binding.channelListContainer.columnCount = if (isCompactMobile) 1 else 2

        // Device-appropriate copy
        if (isTvDevice) {
            binding.txtErrorHint.text = getString(R.string.tv_error_hint)
            binding.txtGuideHint.text = "Select with remote • [BACK] to close"
            binding.txtStandbyDesc.text = getString(R.string.standby_subtitle)
            binding.txtStandbyAction.text = getString(R.string.press_ok_to_power)
            binding.txtStandbyTip.text =
                "Tip: You can also press ▲ / ▼ or ◀ / ▶ to wake TV and switch channels"
        } else {
            binding.txtErrorHint.text = getString(R.string.mobile_error_hint)
            binding.txtGuideHint.text = "Tap category • Tap outside to close"
            binding.txtStandbyDesc.text = getString(R.string.standby_subtitle_mobile)
            binding.txtStandbyAction.text = getString(R.string.tap_to_power)
            binding.txtStandbyTip.text =
                "Tip: Swipe ▲ / ▼ for channels or ◀ / ▶ for categories to wake & play"
        }

        // Responsive standby logo sizing
        val logoParams = binding.imgBindsol.layoutParams
        if (isCompactMobile) {
            logoParams.width = DeviceUtils.dpToPx(this, 200)
            logoParams.height = DeviceUtils.dpToPx(this, 150)
        } else {
            logoParams.width = DeviceUtils.dpToPx(this, 260)
            logoParams.height = DeviceUtils.dpToPx(this, 200)
        }
        binding.imgBindsol.layoutParams = logoParams

        binding.btnMobileAspect.text = if (isZoomResizeMode) "⤡ Fill" else "⤢ Fit"
        binding.btnMobileRotate.text = if (isLandscape) "▯ Portrait" else "▭ Landscape"
    }

    private fun populateCategoryChips() {
        binding.categoryChipsContainer.removeAllViews()
        val inflater = layoutInflater

        repository.categories.forEachIndexed { index, category ->
            val chipView = inflater.inflate(
                R.layout.item_category_chip,
                binding.categoryChipsContainer,
                false
            ) as TextView
            chipView.text = "${index + 1}. ${category.name}"
            chipView.setOnClickListener {
                switchCategory(index)
            }
            binding.categoryChipsContainer.addView(chipView)
        }
        updateCategoryChipsSelection()
    }

    private fun populateGuideGrid() {
        binding.guideGridContainer.removeAllViews()
        val inflater = layoutInflater
        val totalCats = repository.categories.size
        binding.txtGuideHeader.text = "📺 All Channel Categories ($totalCats)"

        repository.categories.forEachIndexed { index, category ->
            val itemView = inflater.inflate(
                R.layout.item_guide_category,
                binding.guideGridContainer,
                false
            ) as LinearLayout
            val titleView = itemView.findViewById<TextView>(R.id.txt_guide_cat_title)
            val countView = itemView.findViewById<TextView>(R.id.txt_guide_cat_count)

            titleView.text = "${index + 1}. ${category.name}"
            countView.text = "${category.channels.size} live channels"

            if (index == repository.currentCategoryIndex) {
                itemView.setBackgroundResource(R.drawable.bg_category_active)
            } else {
                itemView.setBackgroundResource(R.drawable.bg_category_inactive)
            }

            val param = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            }
            itemView.layoutParams = param

            itemView.setOnClickListener {
                switchCategory(index)
                hideCategoryGuide()
            }
            binding.guideGridContainer.addView(itemView)
        }
    }

    private fun populateChannelListGrid() {
        binding.channelListContainer.removeAllViews()
        val category = repository.getCurrentCategory() ?: return
        val catNum = repository.currentCategoryIndex + 1
        val totalCats = repository.categories.size
        binding.txtChannelListHeader.text =
            "${category.name} [$catNum/$totalCats] • ${category.channels.size} Channels"

        val inflater = layoutInflater
        category.channels.forEachIndexed { index, channel ->
            val rowView = inflater.inflate(
                R.layout.item_channel_row,
                binding.channelListContainer,
                false
            ) as LinearLayout
            val numView = rowView.findViewById<TextView>(R.id.txt_row_ch_num)
            val nameView = rowView.findViewById<TextView>(R.id.txt_row_ch_name)
            val metaView = rowView.findViewById<TextView>(R.id.txt_row_ch_meta)
            val playingView = rowView.findViewById<TextView>(R.id.txt_row_ch_playing)

            numView.text = String.format("%02d", index + 1)
            nameView.text = channel.name
            metaView.text = if (!channel.dir.isNullOrBlank()) {
                "${category.name} • Dir: ${channel.dir}"
            } else {
                "${category.name} • Live Stream"
            }

            val isActive = index == repository.currentChannelIndex
            playingView.visibility = if (isActive) View.VISIBLE else View.GONE
            rowView.setBackgroundResource(
                if (isActive) R.drawable.bg_category_active else R.drawable.bg_category_inactive
            )

            val param = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            }
            rowView.layoutParams = param

            rowView.setOnClickListener {
                selectChannel(index)
                hideChannelList()
            }
            binding.channelListContainer.addView(rowView)
        }
    }

    private fun updateCategoryChipsSelection() {
        val currentIndex = repository.currentCategoryIndex
        val totalCategories = repository.categories.size
        val currentCategory = repository.getCurrentCategory()

        if (currentCategory != null) {
            val isCompactMobile = !isTvDevice && !DeviceUtils.isLandscape(this)
            binding.txtCategoryHeader.text = if (isCompactMobile) {
                "◀  [${currentIndex + 1}/$totalCategories] ${currentCategory.name.uppercase()}  ▶"
            } else {
                "◀  CATEGORY [${currentIndex + 1}/$totalCategories]: ${currentCategory.name.uppercase()}  ▶"
            }
        }

        for (i in 0 until binding.categoryChipsContainer.childCount) {
            val child = binding.categoryChipsContainer.getChildAt(i) as? TextView ?: continue
            if (i == currentIndex) {
                child.setBackgroundResource(R.drawable.bg_category_active)
                child.setTextColor(ContextCompat.getColor(this, R.color.tv_accent))
                child.elevation = 6f

                binding.categoryScroll.post {
                    val scrollX =
                        child.left - (binding.categoryScroll.width / 2) + (child.width / 2)
                    binding.categoryScroll.smoothScrollTo(scrollX.coerceAtLeast(0), 0)
                }
            } else {
                child.setBackgroundResource(R.drawable.bg_category_inactive)
                child.setTextColor(ContextCompat.getColor(this, R.color.tv_text_secondary))
                child.elevation = 0f
            }
        }
    }

    private fun showCategoryHud(
        categoryName: String,
        channelName: String,
        catIndex: Int,
        totalCats: Int
    ) {
        hudHandler.removeCallbacks(hideHudRunnable)
        binding.categorySwitchHud.animate().cancel()
        binding.categorySwitchHud.animate().setListener(null)
        binding.txtHudCategoryTitle.text =
            "◀  CATEGORY [${catIndex + 1}/$totalCats]: ${categoryName.uppercase()}  ▶"
        binding.txtHudChannelInfo.text = "Tuning Channel: $channelName"

        binding.categorySwitchHud.visibility = View.VISIBLE
        binding.categorySwitchHud.alpha = 1f

        hudHandler.postDelayed(hideHudRunnable, 2200L)
    }

    private fun hideCategoryHud() {
        if (binding.categorySwitchHud.visibility != View.VISIBLE) return
        binding.categorySwitchHud.animate().cancel()
        binding.categorySwitchHud.animate()
            .alpha(0f)
            .setDuration(250)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    binding.categorySwitchHud.visibility = View.GONE
                }
            })
            .start()
    }

    private fun initPlayer() {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                2000,  // Min buffer before playback starts
                15000, // Max buffer
                1000,  // Buffer for playback start
                1500   // Buffer for playback after rebuffer
            )
            .build()

        player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .build()

        binding.playerView.player = player
        binding.playerView.useController = false

        player?.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        if (isStreamingActive) {
                            binding.loadingView.visibility = View.VISIBLE
                        }
                    }
                    Player.STATE_READY -> {
                        binding.loadingView.visibility = View.GONE
                        binding.errorView.visibility = View.GONE
                    }
                    Player.STATE_ENDED -> {
                        Log.d(TAG, "Stream ended. Re-tuning channel...")
                        playCurrentChannel()
                    }
                    Player.STATE_IDLE -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "ExoPlayer playback error: ${error.message}", error)
                if (isStreamingActive) {
                    binding.loadingView.visibility = View.GONE
                    binding.errorView.visibility = View.VISIBLE
                    binding.txtErrorMsg.text = getString(R.string.stream_error)

                    tuningHandler.postDelayed({
                        if (isStreamingActive && binding.errorView.visibility == View.VISIBLE) {
                            playCurrentChannel()
                        }
                    }, 4000)
                }
            }
        })
    }

    private fun loadDefaultChannels() {
        val currentChannel = repository.getCurrentChannel()
        if (currentChannel != null) {
            updateOsdInfo(showImmediately = true)
            playChannel(currentChannel)
        }
    }

    private fun playChannel(channel: Channel) {
        if (!isStreamingActive) {
            return
        }

        binding.errorView.visibility = View.GONE
        binding.loadingView.visibility = View.VISIBLE
        binding.txtLoading.text = "Tuning ${channel.name}…"

        pendingPlayRunnable?.let { tuningHandler.removeCallbacks(it) }

        val runnable = Runnable {
            try {
                val userAgent =
                    "Mozilla/5.0 (Linux; Android TV; MX-TV/1.2) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0"
                val dataSourceFactory = DefaultHttpDataSource.Factory()
                    .setUserAgent(userAgent)
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(8000)
                    .setReadTimeoutMs(8000)

                val mediaSource: MediaSource = HlsMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(channel.url))

                player?.apply {
                    setMediaSource(mediaSource)
                    prepare()
                    playWhenReady = true
                }
                Log.d(TAG, "Playing channel: ${channel.name} -> ${channel.url}")
            } catch (e: Exception) {
                Log.e(TAG, "Error initiating channel playback", e)
                binding.loadingView.visibility = View.GONE
                binding.errorView.visibility = View.VISIBLE
            }
        }

        pendingPlayRunnable = runnable
        tuningHandler.postDelayed(runnable, 200)
    }

    private fun playCurrentChannel() {
        repository.getCurrentChannel()?.let { playChannel(it) }
    }

    private fun turnOffStreaming() {
        if (!isStreamingActive) return
        isStreamingActive = false
        pendingPlayRunnable?.let { tuningHandler.removeCallbacks(it) }
        player?.stop()
        player?.clearMediaItems()

        hideOsd(immediate = true)
        hideCategoryGuide()
        hideChannelList()
        hideCategoryHud()
        binding.loadingView.visibility = View.GONE
        binding.errorView.visibility = View.GONE

        binding.standbyOverlay.animate().cancel()
        binding.standbyOverlay.alpha = 0f
        binding.standbyOverlay.visibility = View.VISIBLE
        val catCount = repository.categories.size
        val modeDesc = if (isTvDevice) {
            getString(R.string.standby_subtitle)
        } else {
            getString(R.string.standby_subtitle_mobile)
        }
        binding.txtStandbyDesc.text = "$modeDesc\nMX TV v1.3.1 ($catCount Categories Loaded)"
        binding.standbyOverlay.animate()
            .alpha(1f)
            .setDuration(350)
            .setListener(null)
            .start()

        Log.d(TAG, "Streaming switched OFF. Standby screen active.")
    }

    private fun turnOnStreaming() {
        if (isStreamingActive) return
        isStreamingActive = true
        binding.standbyOverlay.animate().cancel()
        binding.standbyOverlay.animate()
            .alpha(0f)
            .setDuration(250)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    binding.standbyOverlay.visibility = View.GONE
                }
            })
            .start()

        updateOsdInfo(showImmediately = true)
        playCurrentChannel()

        Log.d(TAG, "Streaming switched ON. Resuming playback.")
    }

    private fun toggleStreamingPower() {
        if (isStreamingActive) {
            turnOffStreaming()
        } else {
            turnOnStreaming()
        }
    }

    private fun navigateChannel(offset: Int) {
        if (!isStreamingActive) {
            isStreamingActive = true
            binding.standbyOverlay.visibility = View.GONE
        }

        val channel = if (offset > 0) {
            repository.nextChannel()
        } else {
            repository.previousChannel()
        }

        if (channel != null) {
            updateOsdInfo(showImmediately = true)
            playChannel(channel)
        }
    }

    private fun selectChannel(index: Int) {
        if (!isStreamingActive) {
            isStreamingActive = true
            binding.standbyOverlay.visibility = View.GONE
        }

        val channel = repository.setChannel(index)
        if (channel != null) {
            updateOsdInfo(showImmediately = true)
            playChannel(channel)
        }
    }

    private fun navigateCategory(offset: Int) {
        if (!isStreamingActive) {
            isStreamingActive = true
            binding.standbyOverlay.visibility = View.GONE
        }

        val pair = if (offset > 0) {
            repository.nextCategory()
        } else {
            repository.previousCategory()
        }

        if (pair != null) {
            val (cat, channel) = pair
            updateCategoryChipsSelection()
            updateOsdInfo(showImmediately = true)
            showCategoryHud(
                cat.name,
                channel.name,
                repository.currentCategoryIndex,
                repository.categories.size
            )
            playChannel(channel)
        }
    }

    private fun switchCategory(index: Int) {
        if (!isStreamingActive) {
            isStreamingActive = true
            binding.standbyOverlay.visibility = View.GONE
        }
        val pair = repository.setCategory(index)
        if (pair != null) {
            val (cat, channel) = pair
            updateCategoryChipsSelection()
            updateOsdInfo(showImmediately = true)
            showCategoryHud(
                cat.name,
                channel.name,
                repository.currentCategoryIndex,
                repository.categories.size
            )
            playChannel(channel)
        }
    }

    private fun toggleCategoryGuide() {
        if (binding.categoryGuideOverlay.visibility == View.VISIBLE) {
            hideCategoryGuide()
        } else {
            showCategoryGuide()
        }
    }

    private fun showCategoryGuide() {
        hideOsd(immediate = true)
        hideCategoryHud()
        hideChannelList()
        populateGuideGrid()
        binding.categoryGuideOverlay.animate().cancel()
        binding.categoryGuideOverlay.alpha = 0f
        binding.categoryGuideOverlay.visibility = View.VISIBLE
        binding.categoryGuideOverlay.animate().alpha(1f).setDuration(200).setListener(null).start()
    }

    private fun hideCategoryGuide() {
        if (binding.categoryGuideOverlay.visibility == View.VISIBLE) {
            binding.categoryGuideOverlay.animate().cancel()
            binding.categoryGuideOverlay.animate().alpha(0f).setDuration(150)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        binding.categoryGuideOverlay.visibility = View.GONE
                    }
                }).start()
        }
    }

    private fun showChannelList() {
        hideOsd(immediate = true)
        hideCategoryHud()
        hideCategoryGuide()
        populateChannelListGrid()
        binding.channelListOverlay.animate().cancel()
        binding.channelListOverlay.alpha = 0f
        binding.channelListOverlay.visibility = View.VISIBLE
        binding.channelListOverlay.animate().alpha(1f).setDuration(200).setListener(null).start()
    }

    private fun hideChannelList() {
        if (binding.channelListOverlay.visibility == View.VISIBLE) {
            binding.channelListOverlay.animate().cancel()
            binding.channelListOverlay.animate().alpha(0f).setDuration(150)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        binding.channelListOverlay.visibility = View.GONE
                    }
                }).start()
        }
    }

    private fun updateOsdInfo(showImmediately: Boolean) {
        val cat = repository.getCurrentCategory() ?: return
        val ch = repository.getCurrentChannel() ?: return

        val chNum = repository.currentChannelIndex + 1
        val totalChannels = cat.channels.size
        val catNum = repository.currentCategoryIndex + 1
        val totalCats = repository.categories.size

        binding.txtChannelBadge.text = String.format("CH %02d", chNum)
        binding.txtChannelName.text = ch.name

        val dirInfo = if (!ch.dir.isNullOrBlank()) " • Dir: ${ch.dir}" else ""
        binding.txtChannelSubtitle.text =
            "Category [$catNum/$totalCats]: ${cat.name} • Channel $chNum of $totalChannels$dirInfo • MX TV v1.3.1"

        updateCategoryChipsSelection()

        if (showImmediately) {
            showOsd()
        }
    }

    private fun showOsd(durationMs: Long = 4500L) {
        if (!isStreamingActive) return

        osdHandler.removeCallbacks(hideOsdRunnable)

        if (!isOsdVisible) {
            binding.osdOverlay.animate().cancel()
            binding.osdOverlay.visibility = View.VISIBLE
            binding.osdOverlay.alpha = 0f
            binding.osdOverlay.animate()
                .alpha(1f)
                .setDuration(200)
                .setListener(null)
                .start()
            isOsdVisible = true
        }

        osdHandler.postDelayed(hideOsdRunnable, durationMs)
    }

    private fun hideOsd(immediate: Boolean = false) {
        osdHandler.removeCallbacks(hideOsdRunnable)
        if (!isOsdVisible && !immediate) return

        binding.osdOverlay.animate().cancel()
        if (immediate) {
            binding.osdOverlay.animate().setListener(null)
            binding.osdOverlay.visibility = View.GONE
            isOsdVisible = false
        } else {
            binding.osdOverlay.animate()
                .alpha(0f)
                .setDuration(300)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        binding.osdOverlay.visibility = View.GONE
                        isOsdVisible = false
                    }
                })
                .start()
        }
    }

    /**
     * Complete TV Remote Key handling covering all Android TV remotes
     * (and Bluetooth remotes / keyboards if connected to mobile/tablet).
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val isModalOpen = binding.categoryGuideOverlay.visibility == View.VISIBLE ||
                binding.channelListOverlay.visibility == View.VISIBLE

        // Left / Right Remote Navigation: Changes Category
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_SYSTEM_NAVIGATION_LEFT ||
            keyCode == KeyEvent.KEYCODE_PAGE_UP ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS ||
            keyCode == KeyEvent.KEYCODE_MEDIA_REWIND
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (isModalOpen) {
                    return super.dispatchKeyEvent(event)
                }
                navigateCategory(offset = -1)
            }
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
            keyCode == KeyEvent.KEYCODE_SYSTEM_NAVIGATION_RIGHT ||
            keyCode == KeyEvent.KEYCODE_PAGE_DOWN ||
            keyCode == KeyEvent.KEYCODE_MEDIA_NEXT ||
            keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (isModalOpen) {
                    return super.dispatchKeyEvent(event)
                }
                navigateCategory(offset = 1)
            }
            return true
        }

        // Up / Down Remote Navigation: Changes Channel
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_CHANNEL_UP) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (isModalOpen) {
                    return super.dispatchKeyEvent(event)
                }
                navigateChannel(offset = -1)
            }
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (isModalOpen) {
                    return super.dispatchKeyEvent(event)
                }
                navigateChannel(offset = 1)
            }
            return true
        }

        // OK / Center Button: Turn Off / Turn On TV Standby
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (isModalOpen) {
                    return super.dispatchKeyEvent(event)
                }
                toggleStreamingPower()
            }
            return true
        }

        // Menu / Guide / Info buttons: Show full category guide
        if (keyCode == KeyEvent.KEYCODE_MENU ||
            keyCode == KeyEvent.KEYCODE_GUIDE ||
            keyCode == KeyEvent.KEYCODE_INFO ||
            keyCode == KeyEvent.KEYCODE_TV ||
            keyCode == KeyEvent.KEYCODE_WINDOW
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                toggleCategoryGuide()
            }
            return true
        }

        // Back Button
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                handleBackAction()
            }
            return true
        }

        // Media Play/Pause keys
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            if (event.action == KeyEvent.ACTION_DOWN) toggleStreamingPower()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_MEDIA_STOP) {
            if (event.action == KeyEvent.ACTION_DOWN) turnOffStreaming()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY) {
            if (event.action == KeyEvent.ACTION_DOWN && !isStreamingActive) turnOnStreaming()
            return true
        }

        return super.dispatchKeyEvent(event)
    }

    override fun onStart() {
        super.onStart()
        if (isStreamingActive && player?.playbackState == Player.STATE_IDLE) {
            playCurrentChannel()
        }
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        osdHandler.removeCallbacksAndMessages(null)
        hudHandler.removeCallbacksAndMessages(null)
        tuningHandler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
    }

    companion object {
        private const val TAG = "MXTV_MainActivity"
    }
}
