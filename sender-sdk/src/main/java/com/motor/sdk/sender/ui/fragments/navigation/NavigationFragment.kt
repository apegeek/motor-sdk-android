package com.motor.sdk.sender.ui.fragments.navigation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Bundle
import android.os.Looper
import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.motor.sdk.sender.R
import com.motor.sdk.sender.map.MapEngine
import com.motor.sdk.sender.model.Location
import com.motor.sdk.sender.model.NavigationMode
import com.motor.sdk.sender.model.SDKError
import com.motor.sdk.sender.model.TBTNavigation
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.PolylineOptions
import com.motor.sdk.sender.SenderSDK
import android.app.AlertDialog
import android.widget.EditText
import com.amap.api.services.core.PoiItem
import com.amap.api.services.poisearch.PoiResult
import com.amap.api.services.poisearch.PoiSearch
import com.amap.api.navi.AMapNavi
import com.amap.api.navi.AMapNaviListener
import com.amap.api.navi.enums.NaviType
import com.amap.api.navi.model.*
import com.amap.api.maps.MapView
import com.amap.api.maps.model.Poi
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.model.Polyline
import android.util.TypedValue
import android.text.Editable
import android.text.TextWatcher
import com.amap.api.services.help.Inputtips
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.Marker
import com.amap.api.services.help.InputtipsQuery
import com.amap.api.services.help.Tip
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Color
import androidx.constraintlayout.widget.Group
import androidx.core.view.ViewCompat
import com.motor.sdk.sender.ui.main.MainActivity
import com.motor.sdk.sender.ui.state.CastingState
import com.motor.sdk.sender.streaming.VideoFrameProvider

import com.motor.sdk.sender.ui.state.CastingStateListener

/**
 * 导航Fragment
 * 显示地图和导航功能
 * 100% 还原设计图 UI
 */
class NavigationFragment : Fragment(), CastingStateListener {
    
    private var myNaviListener: AMapNaviListener? = null
    
    private lateinit var mapView: MapView
    private lateinit var searchBar: View
    private lateinit var zoomInBtn: ImageButton
    private lateinit var zoomOutBtn: ImageButton
    private lateinit var locationBtn: ImageButton
    private lateinit var legacyMapUiLayer: View
    
    private lateinit var positionLayout: View
    private lateinit var tvPoiName: TextView
    private lateinit var tvPoiAddress: TextView
    private lateinit var btnGoNavi: View
    
    // Waypoint Views
    private lateinit var btnAddWaypoint: View
    private lateinit var llWaypointsContainer: android.widget.LinearLayout
    private val pendingWaypoints = mutableListOf<Location?>()
    private var activeWaypointIndex = -1

    // Flow Views
    private lateinit var layoutSearchPage: View
    private lateinit var layoutRoutePanel: View
    private lateinit var layoutProjectionMode: View
    
    private lateinit var tvStartName: TextView
    private lateinit var tvEndName: TextView
    private lateinit var tvDest: TextView
    private lateinit var cvTopRouteCard: CardView
    private lateinit var btnSwapRoute: View

    private lateinit var hsvRouteCards: View
    private lateinit var llRouteCardsContainer: View
    
    private lateinit var routeOption0: View
    private lateinit var routeOption1: View
    private lateinit var routeOption2: View
    
    private lateinit var tvRoute0Title: TextView
    private lateinit var tvRoute0Tag: TextView
    private lateinit var tvRoute0Time: TextView
    private var tvRoute0Distance: TextView? = null
    
    private lateinit var tvRoute1Title: TextView
    private lateinit var tvRoute1Tag: TextView
    private lateinit var tvRoute1Time: TextView
    private var tvRoute1Distance: TextView? = null
    
    private lateinit var tvRoute2Title: TextView
    private lateinit var tvRoute2Tag: TextView
    private lateinit var tvRoute2Time: TextView
    private var tvRoute2Distance: TextView? = null
    private var pbPlanning: View? = null

    private lateinit var btnStartNavi: View
    
    private lateinit var projectionWarning: View
    private lateinit var projectionWarningText: TextView
    private lateinit var projectionWarningAction: View
    private lateinit var projectionBtnZoomIn: View
    private lateinit var projectionBtnZoomOut: View
    private lateinit var projectionBtnChangeDest: View
    private lateinit var projectionTvCheckOnDash: TextView
    
    // Search History
    private lateinit var llHistoryList: android.widget.LinearLayout
    private lateinit var llSuggestionList: android.widget.LinearLayout
    private lateinit var etSearchInput: EditText
    private lateinit var btnCancelSearch: TextView
    private lateinit var ivClearHistory: ImageView
    private lateinit var rlHistoryHeader: View
    
    // Categories
    private lateinit var btnCategoryDining: View
    private lateinit var btnCategoryGas: View
    private lateinit var btnCategoryParking: View
    private lateinit var btnCategoryCharging: View
    private lateinit var btnCategorySpots: View
    
    private val PREF_NAME = "search_history_prefs"
    private val KEY_HISTORY = "history_list"
    
    data class SearchHistoryItem(
        val name: String,
        val address: String,
        val lat: Double,
        val lon: Double
    )
    
    private var aMap: com.amap.api.maps.AMap? = null
    private var pendingStartLocation: Location? = null
    private var pendingEndLocation: Location? = null
    private var pendingDestinationName: String? = null
    private var pendingDestinationAddress: String? = null
    private var pendingWaypointLocation: Location? = null
    private var isSearchingForWaypoint: Boolean = false
    
    private var isNavigating = false

    private var aMapNavi: AMapNavi? = null
    private var routeIds: IntArray? = null
    private var selectedRouteIndex = 0
    private data class RoutePolylineSet(
        val outer: Polyline,
        val inner: Polyline
    )

    private val routePolylineSets: MutableMap<Int, RoutePolylineSet> = linkedMapOf()
    private var startMarker: Marker? = null
    private var endMarker: Marker? = null
    private var carMarker: Marker? = null

    private val searchHandler = Handler(Looper.getMainLooper())
    private var pendingSuggestRunnable: Runnable? = null
    
    private val navigationCallback = object : SenderSDK.NavigationCallback {
        override fun onNavigationStarted() {
            activity?.runOnUiThread {
                Toast.makeText(context, "导航已开始", Toast.LENGTH_SHORT).show()
            }
        }

        override fun onNavigationUpdate(tbtData: TBTNavigation) {
            // TBT info is handled by custom UI if needed
        }

        override fun onNavigationEnded() {
            activity?.runOnUiThread {
                Toast.makeText(context, "导航已结束", Toast.LENGTH_SHORT).show()
            }
        }

        override fun onRouteCalculated(routePoints: List<Location>) {
            // Route drawing handled by AMap
        }

        override fun onNavigationFailed(error: SDKError) {
            activity?.runOnUiThread {
                Toast.makeText(context, "导航失败: ${error.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    
    private val locationPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineLocationGranted = permissions.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false)
        val coarseLocationGranted = permissions.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false)
        
        if (fineLocationGranted || coarseLocationGranted) {
            initMap()
        } else {
            Toast.makeText(context, "需要位置权限才能显示当前位置", Toast.LENGTH_SHORT).show()
        }
    }

    private val screenCaptureRequest = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        val data = result.data

        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val sdk = com.motor.sdk.sender.ui.SenderUI.getSDKInstance()
            if (sdk == null) {
                castingStateManager?.updateState(CastingState.IDLE)
                Toast.makeText(requireContext(), "SDK未初始化", Toast.LENGTH_SHORT).show()
                updateProjectionWarningUi()
                updateProjectionHintText(connected = false, streaming = false)
                return@registerForActivityResult
            }

            sdk.startScreenMirroring(result.resultCode, data, object : SenderSDK.StreamingCallback {
                override fun onStreamingStarted() {
                    activity?.runOnUiThread {
                        castingStateManager?.updateState(CastingState.ACTIVE)
                        updateProjectionWarningUi()
                        updateProjectionHintText(connected = true, streaming = true)
                        Toast.makeText(requireContext(), "投屏已启动", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onStreamingFailed(error: SDKError) {
                    activity?.runOnUiThread {
                        castingStateManager?.updateState(CastingState.ERROR)
                        Toast.makeText(requireContext(), "投屏启动失败: ${error.message}", Toast.LENGTH_LONG).show()
                        updateProjectionWarningUi()
                        updateProjectionHintText(connected = sdk.isConnected(), streaming = sdk.isStreaming())
                    }
                }

                override fun onStreamingStopped() {
                    activity?.runOnUiThread {
                        castingStateManager?.updateState(CastingState.IDLE)
                        updateProjectionWarningUi()
                        updateProjectionHintText(connected = sdk.isConnected(), streaming = false)
                    }
                }

                override fun onDurationWarning(durationMs: Long) {
                }
            })
        } else {
            castingStateManager?.updateState(CastingState.IDLE)
            Toast.makeText(requireContext(), "需要屏幕录制权限才能投屏", Toast.LENGTH_SHORT).show()
            updateProjectionWarningUi()
            val sdk = com.motor.sdk.sender.ui.SenderUI.getSDKInstance()
            updateProjectionHintText(connected = sdk?.isConnected() == true, streaming = sdk?.isStreaming() == true)
        }
    }
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_navigation, container, false)
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        // Bind Views
        mapView = view.findViewById(R.id.map_view)
        mapView.onCreate(savedInstanceState)
        
        searchBar = view.findViewById(R.id.search_mainMap)
        zoomInBtn = view.findViewById(R.id.btn_add)
        zoomOutBtn = view.findViewById(R.id.btn_reduce)
        locationBtn = view.findViewById(R.id.btn_returnmylocation)
        legacyMapUiLayer = view.findViewById(R.id.map_layout)
        
        positionLayout = view.findViewById(R.id.position_layout)
        tvPoiName = view.findViewById(R.id.tv_name)
        tvPoiAddress = view.findViewById(R.id.tv_address)
        btnGoNavi = view.findViewById(R.id.ll_gonavi)
        
        // Bind Flow Views
        layoutSearchPage = view.findViewById(R.id.layout_search_page)
        layoutRoutePanel = view.findViewById(R.id.layout_route_panel)
        layoutProjectionMode = view.findViewById(R.id.layout_projection_mode)

        // Bind Search Page Views
        llHistoryList = layoutSearchPage.findViewById(R.id.ll_history_list)
        llSuggestionList = layoutSearchPage.findViewById(R.id.ll_suggestion_list)
        etSearchInput = layoutSearchPage.findViewById(R.id.tv_search_hint)
        btnCancelSearch = layoutSearchPage.findViewById(R.id.btn_cancel_search)
        ivClearHistory = layoutSearchPage.findViewById(R.id.iv_clear_history)
        rlHistoryHeader = layoutSearchPage.findViewById(R.id.rl_history_header)
        
        btnCategoryDining = layoutSearchPage.findViewById(R.id.btn_category_dining)
        btnCategoryGas = layoutSearchPage.findViewById(R.id.btn_category_gas)
        btnCategoryParking = layoutSearchPage.findViewById(R.id.btn_category_parking)
        btnCategoryCharging = layoutSearchPage.findViewById(R.id.btn_category_charging)
        btnCategorySpots = layoutSearchPage.findViewById(R.id.btn_category_spots)
        
        // Bind Top Route Card
        cvTopRouteCard = view.findViewById(R.id.cv_top_route_card)
        tvStartName = view.findViewById(R.id.tv_start_name)
        tvEndName = view.findViewById(R.id.tv_end_name)
        btnSwapRoute = view.findViewById(R.id.btn_swap_route)
        
        // Bind Route Option Cards
        hsvRouteCards = view.findViewById(R.id.hsv_route_cards)
        llRouteCardsContainer = view.findViewById(R.id.ll_route_cards_container)
        
        routeOption0 = view.findViewById(R.id.route_option_0)
        tvRoute0Title = view.findViewById(R.id.tv_route0_title)
        tvRoute0Time = view.findViewById(R.id.tv_route0_time)
        tvRoute0Tag = view.findViewById(R.id.tv_route0_tag)
        tvRoute0Distance = view.findViewById(R.id.tv_route0_distance)
        
        routeOption1 = view.findViewById(R.id.route_option_1)
        tvRoute1Title = view.findViewById(R.id.tv_route1_title)
        tvRoute1Time = view.findViewById(R.id.tv_route1_time)
        tvRoute1Tag = view.findViewById(R.id.tv_route1_tag)
        tvRoute1Distance = view.findViewById(R.id.tv_route1_distance)
        
        routeOption2 = view.findViewById(R.id.route_option_2)
        tvRoute2Title = view.findViewById(R.id.tv_route2_title)
        tvRoute2Time = view.findViewById(R.id.tv_route2_time)
        tvRoute2Tag = view.findViewById(R.id.tv_route2_tag)
        tvRoute2Distance = view.findViewById(R.id.tv_route2_distance)
        pbPlanning = view.findViewById(R.id.pb_planning)
        
        // Bind Waypoint UI
        btnAddWaypoint = view.findViewById(R.id.btn_add_waypoint)
        llWaypointsContainer = view.findViewById(R.id.ll_waypoints_container)

        // Bind Bottom Sheet
        btnStartNavi = view.findViewById(R.id.btn_start_navi)

        projectionWarning = view.findViewById(R.id.ll_warning)
        projectionWarningText = view.findViewById(R.id.tv_warning_text)
        projectionWarningAction = view.findViewById(R.id.btn_warning_action)
        projectionBtnZoomIn = view.findViewById(R.id.btn_zoom_in)
        projectionBtnZoomOut = view.findViewById(R.id.btn_zoom_out)
        projectionBtnChangeDest = view.findViewById(R.id.btn_change_dest)
        projectionTvCheckOnDash = view.findViewById(R.id.tv_check_on_dash)
        tvDest = view.findViewById(R.id.tv_dest)

        initMap()
        initListeners()
        checkPermissions()
        
        aMapNavi = try {
            AMapNavi.getInstance(requireContext()).also { navi ->
                myNaviListener = createNaviListener()
                myNaviListener?.let { navi.addAMapNaviListener(it) }
            }
        } catch (e: Throwable) {
            null
        }

        layoutSearchPage.bringToFront()
        layoutProjectionMode.bringToFront()
        positionLayout.bringToFront()
        legacyMapUiLayer.visibility = View.INVISIBLE

        if (isBackgroundMode) {
            // If started in background mode, apply it now
            enterBackgroundCastingMode()
        } else {
            layoutSearchPage.visibility = View.VISIBLE
            updateHistoryUI()
            updateSuggestionUI(emptyList())
        }
    }
    
    override fun onResume() {
        super.onResume()
        mapView.onResume()
        startMapCastingIfNeeded()
    }
    
    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }
    
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        // No orientation changes
    }
    
    override fun onCastingStateChanged(state: CastingState) {
        if (state == CastingState.IDLE) {
            // If casting stopped (e.g. phone mirroring ended), try to restart map casting
            startMapCastingIfNeeded()
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        mapView.onDestroy()
        routePolylineSets.clear()
        startMarker = null
        endMarker = null
        runCatching { com.motor.sdk.sender.ui.SenderUI.getSDKInstance()?.stopScreenMirroring() }
        try {
            myNaviListener?.let { listener ->
                aMapNavi?.removeAMapNaviListener(listener)
            }
            AMapNavi.destroy()
        } catch (_: Throwable) {
        } finally {
            aMapNavi = null
            myNaviListener = null
        }
    }
    
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mapView.onSaveInstanceState(outState)
    }
    
    private fun initListeners() {
        // Main Map Search Bar
        searchBar.setOnClickListener {
            layoutSearchPage.visibility = View.VISIBLE
            updateHistoryUI()
        }
        
        // Search Page Listeners
        btnCancelSearch.setOnClickListener {
            layoutSearchPage.visibility = View.GONE
            // Hide keyboard
            val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            imm?.hideSoftInputFromWindow(etSearchInput.windowToken, 0)
        }

        // Category Listeners
        val categoryListener = View.OnClickListener { v ->
            val keyword = when (v.id) {
                R.id.btn_category_dining -> "美食"
                R.id.btn_category_gas -> "加油站"
                R.id.btn_category_parking -> "停车场"
                R.id.btn_category_charging -> "充电站"
                R.id.btn_category_spots -> "景点"
                else -> ""
            }
            if (keyword.isNotEmpty()) {
                etSearchInput.setText(keyword)
                etSearchInput.setSelection(keyword.length)
                performSearch()
            }
        }
        
        btnCategoryDining.setOnClickListener(categoryListener)
        btnCategoryGas.setOnClickListener(categoryListener)
        btnCategoryParking.setOnClickListener(categoryListener)
        btnCategoryCharging.setOnClickListener(categoryListener)
        btnCategorySpots.setOnClickListener(categoryListener)
        
        etSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val keyword = s?.toString()?.trim().orEmpty()
                pendingSuggestRunnable?.let { searchHandler.removeCallbacks(it) }
                if (keyword.isEmpty()) {
                    updateSuggestionUI(emptyList())
                    updateHistoryUI()
                    return
                }
                pendingSuggestRunnable = Runnable {
                    requestInputTips(keyword)
                }.also { searchHandler.postDelayed(it, 250) }
            }
        })

        etSearchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                performSearch()
                true
            } else {
                false
            }
        }
        
        // Clear History
        ivClearHistory.setOnClickListener {
            clearSearchHistory()
        }

        // Route Panel Listeners
        btnStartNavi.setOnClickListener { startNavi() }
        
        btnSwapRoute.setOnClickListener {
            val start = pendingStartLocation
            val end = pendingEndLocation
            if (start != null && end != null) {
                // Swap locations
                val tempLoc = pendingStartLocation
                pendingStartLocation = pendingEndLocation
                pendingEndLocation = tempLoc
                
                // Swap names displayed
                val tempName = tvStartName.text
                tvStartName.text = tvEndName.text
                tvEndName.text = tempName
                
                // Recalculate
                updateRoutePanelLoadingState()
                calculateDriveRoute()
            }
        }
        
        routeOption0.setOnClickListener { selectRoute(0) }
        routeOption1.setOnClickListener { selectRoute(1) }
        routeOption2.setOnClickListener { selectRoute(2) }

        // Projection Mode Listeners
        layoutProjectionMode.findViewById<View>(R.id.btn_end_navi)?.setOnClickListener {
            stopNavi()
        }
        projectionBtnChangeDest.setOnClickListener {
            exitProjectionToSearch()
        }
        projectionBtnZoomIn.setOnClickListener {
            aMap?.moveCamera(CameraUpdateFactory.zoomBy(1f))
        }
        projectionBtnZoomOut.setOnClickListener {
            aMap?.moveCamera(CameraUpdateFactory.zoomBy(-1f))
        }
        projectionWarningAction.setOnClickListener {
            handleProjectionWarningAction()
        }
        
        zoomInBtn.setOnClickListener {
            aMap?.animateCamera(CameraUpdateFactory.zoomIn())
        }
        
        zoomOutBtn.setOnClickListener {
            aMap?.animateCamera(CameraUpdateFactory.zoomOut())
        }
        
        locationBtn.setOnClickListener {
            val myLocation = aMap?.myLocation
            if (myLocation != null) {
                aMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(
                    LatLng(myLocation.latitude, myLocation.longitude), 15f))
            } else {
                Toast.makeText(context, "正在定位...", Toast.LENGTH_SHORT).show()
            }
        }
        
        btnGoNavi.setOnClickListener {
            val end = pendingEndLocation
            if (end != null) {
                val destinationName = (pendingDestinationName
                    ?: end.name
                    ?: tvPoiName.text?.toString()
                    ?: "目的地").trim().ifEmpty { "目的地" }
                setDestinationAndPlanRoute(
                    name = destinationName,
                    address = pendingDestinationAddress ?: tvPoiAddress.text?.toString().orEmpty(),
                    lat = end.latitude,
                    lon = end.longitude
                )
            } else {
                layoutSearchPage.visibility = View.VISIBLE
                updateHistoryUI()
            }
        }
        
        // Waypoint UI Listeners
        btnAddWaypoint.setOnClickListener {
            if (pendingWaypoints.size >= 3) {
                Toast.makeText(context, "最多添加3个途经点", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            isSearchingForWaypoint = true
            layoutSearchPage.visibility = View.VISIBLE
            etSearchInput.hint = "搜索途经点"
            etSearchInput.setText("")
            etSearchInput.requestFocus()
            updateHistoryUI()
            // Show keyboard
            val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            imm?.showSoftInput(etSearchInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
    }
    
    private fun performSearch() {
        val keyword = etSearchInput.text.toString().trim()
        if (keyword.isEmpty()) {
            Toast.makeText(context, "请输入搜索内容", Toast.LENGTH_SHORT).show()
            return
        }
        
        // Hide keyboard
        val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        imm?.hideSoftInputFromWindow(etSearchInput.windowToken, 0)
        
        // Use POI search to find the location
        val query = PoiSearch.Query(keyword, "", "")
        query.pageSize = 1
        val poiSearch = PoiSearch(context, query)
        poiSearch.setOnPoiSearchListener(object : PoiSearch.OnPoiSearchListener {
            override fun onPoiSearched(result: PoiResult?, rCode: Int) {
                if (rCode == 1000 && result != null && result.pois.isNotEmpty()) {
                    val poi = result.pois[0]
                    
                    handleLocationSelection(
                        name = poi.title,
                        address = poi.snippet ?: "",
                        lat = poi.latLonPoint.latitude,
                        lon = poi.latLonPoint.longitude
                    )
                    
                } else {
                    Toast.makeText(context, "未找到相关地点", Toast.LENGTH_SHORT).show()
                }
            }
            override fun onPoiItemSearched(p0: PoiItem?, p1: Int) {}
        })
        poiSearch.searchPOIAsyn()
    }

    private fun requestInputTips(keyword: String) {
        val query = InputtipsQuery(keyword, "").apply {
            cityLimit = false
        }
        val inputTips = Inputtips(requireContext(), query)
        inputTips.setInputtipsListener(object : Inputtips.InputtipsListener {
            override fun onGetInputtips(tips: MutableList<Tip>?, rCode: Int) {
                activity?.runOnUiThread {
                    if (rCode == 1000 && tips != null) {
                        updateSuggestionUI(tips)
                    } else {
                        updateSuggestionUI(emptyList())
                    }
                }
            }
        })
        inputTips.requestInputtipsAsyn()
    }

    private fun updateSuggestionUI(tips: List<Tip>) {
        llSuggestionList.removeAllViews()
        if (tips.isEmpty()) {
            llSuggestionList.visibility = View.GONE
            rlHistoryHeader.visibility = View.VISIBLE
            llHistoryList.visibility = View.VISIBLE
            return
        }

        llSuggestionList.visibility = View.VISIBLE
        rlHistoryHeader.visibility = View.GONE
        llHistoryList.visibility = View.GONE

        val max = minOf(8, tips.size)
        for (i in 0 until max) {
            val tip = tips[i]
            val itemView = LayoutInflater.from(context).inflate(R.layout.item_search_history, llSuggestionList, false)
            val tvName = itemView.findViewById<TextView>(R.id.tv_history_name)
            val tvAddress = itemView.findViewById<TextView>(R.id.tv_history_address)
            val ivGoThere = itemView.findViewById<View>(R.id.iv_go_there)

            tvName.text = tip.name.orEmpty()
            tvAddress.text = tip.address.orEmpty()

            fun onSelectTip() {
                val point = tip.point
                val name = tip.name.orEmpty()
                val address = tip.address.orEmpty()
                if (point != null) {
                    handleLocationSelection(name, address, point.latitude, point.longitude)
                } else {
                    etSearchInput.setText(name)
                    etSearchInput.setSelection(name.length)
                    performSearch()
                }
            }

            itemView.setOnClickListener { onSelectTip() }
            ivGoThere.setOnClickListener { onSelectTip() }

            llSuggestionList.addView(itemView)
        }
    }
    
    private fun saveSearchHistory(name: String, address: String, lat: Double, lon: Double) {
        val history = getSearchHistory().toMutableList()
        // Remove existing item with same name to avoid duplicates
        history.removeAll { it.name == name }
        // Add to top
        history.add(0, SearchHistoryItem(name, address, lat, lon))
        // Limit to 10
        if (history.size > 10) {
            history.removeAt(history.size - 1)
        }
        
        // Save
        val jsonArray = org.json.JSONArray()
        for (item in history) {
            val jsonObj = org.json.JSONObject()
            jsonObj.put("name", item.name)
            jsonObj.put("address", item.address)
            jsonObj.put("lat", item.lat)
            jsonObj.put("lon", item.lon)
            jsonArray.put(jsonObj)
        }
        
        val prefs = context?.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs?.edit()?.putString(KEY_HISTORY, jsonArray.toString())?.apply()
        
        updateHistoryUI()
    }
    
    private fun getSearchHistory(): List<SearchHistoryItem> {
        val list = mutableListOf<SearchHistoryItem>()
        val prefs = context?.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs?.getString(KEY_HISTORY, "")
        
        if (!jsonStr.isNullOrEmpty()) {
            try {
                val jsonArray = org.json.JSONArray(jsonStr)
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    list.add(SearchHistoryItem(
                        obj.getString("name"),
                        obj.optString("address", ""),
                        obj.getDouble("lat"),
                        obj.getDouble("lon")
                    ))
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return list
    }
    
    private fun clearSearchHistory() {
        val prefs = context?.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs?.edit()?.remove(KEY_HISTORY)?.apply()
        updateHistoryUI()
    }
    
    private fun updateHistoryUI() {
        val history = getSearchHistory()
        
        if (history.isEmpty()) {
            rlHistoryHeader.visibility = View.GONE
            llHistoryList.visibility = View.GONE
        } else {
            rlHistoryHeader.visibility = View.VISIBLE
            llHistoryList.visibility = View.VISIBLE
            llHistoryList.removeAllViews()
            
            for (item in history) {
                val itemView = LayoutInflater.from(context).inflate(R.layout.item_search_history, llHistoryList, false)
                val tvName = itemView.findViewById<TextView>(R.id.tv_history_name)
                val tvAddress = itemView.findViewById<TextView>(R.id.tv_history_address)
                val ivGoThere = itemView.findViewById<View>(R.id.iv_go_there)
                
                tvName.text = item.name
                tvAddress.text = item.address
                
                itemView.setOnClickListener {
                    onHistoryItemClick(item)
                }
                
                ivGoThere.setOnClickListener {
                    onHistoryItemClick(item)
                }
                
                llHistoryList.addView(itemView)
            }
        }
    }
    
    private fun onHistoryItemClick(item: SearchHistoryItem) {
        setDestinationAndPlanRoute(item.name, item.address, item.lat, item.lon)
    }

    private fun startNavi() {
        if (aMapNavi == null) return

        // Hide system blue dot, show car marker in onLocationChange
        aMap?.isMyLocationEnabled = false

        // Start casting immediately
        startMapCastingIfNeeded()
        
        // Start simulated navigation for demo, or GPS for real
        aMapNavi?.startNavi(NaviType.GPS)
        
        isNavigating = true
        layoutRoutePanel.visibility = View.GONE
        hsvRouteCards.visibility = View.GONE
        layoutProjectionMode.visibility = View.VISIBLE
        
        tvDest.text = "目的地：${pendingDestinationName ?: ""}"

        // Hide bottom nav
        activity?.findViewById<View>(R.id.bottom_navigation)?.visibility = View.GONE
    }
    
    private fun stopNavi() {
        // Return to Map
        layoutProjectionMode.visibility = View.GONE
        isNavigating = false

        // Show system blue dot
        aMap?.isMyLocationEnabled = true
        // Remove car marker
        carMarker?.remove()
        carMarker = null
        
        // Reset camera tilt
        aMap?.animateCamera(CameraUpdateFactory.changeTilt(0f))

        // Show Bottom Nav
        activity?.findViewById<View>(R.id.bottom_navigation)?.visibility = View.VISIBLE
        
        runCatching {
            val sdk = com.motor.sdk.sender.ui.SenderUI.getSDKInstance()
            sdk?.stopNavigation()
            // sdk?.stopScreenMirroring() // Keep mirroring active
            
            // Re-ensure map casting is active if it was navigating
            startMapCastingIfNeeded()
        }
        
        // Don't set to IDLE if we are still casting
        // (activity as? MainActivity)?.getCastingStateManager()?.updateState(CastingState.IDLE)

        layoutSearchPage.visibility = View.VISIBLE
        hsvRouteCards.visibility = View.GONE
        updateHistoryUI()
        
        // Clear pending routes
        clearRoutePolylines()
        aMap?.clear()
        
        // Re-apply 2D style for map casting
        applyCast2DMapStyleIfNeeded()
    }
    
    private fun exitProjectionToSearch() {
        isNavigating = false
        
        // Reset Map State
        aMap?.isMyLocationEnabled = true
        carMarker?.remove()
        carMarker = null
        aMap?.animateCamera(CameraUpdateFactory.changeTilt(0f))
        
        runCatching {
            val sdk = com.motor.sdk.sender.ui.SenderUI.getSDKInstance()
            sdk?.stopNavigation()
            // Keep screen mirroring active for seamless transition
        }
        // Keep casting state active
        // (activity as? MainActivity)?.getCastingStateManager()?.updateState(CastingState.IDLE)
        
        layoutProjectionMode.visibility = View.GONE
        layoutRoutePanel.visibility = View.GONE
        hsvRouteCards.visibility = View.GONE
        positionLayout.visibility = View.GONE
        layoutSearchPage.visibility = View.VISIBLE
        updateHistoryUI()
    }

    private fun handleProjectionWarningAction() {
        val sdk = com.motor.sdk.sender.ui.SenderUI.getSDKInstance()
        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        val castingState = castingStateManager?.getCurrentState() ?: CastingState.IDLE

        val connected = sdk?.isConnected() == true
        val streaming = sdk?.isStreaming() == true || castingState == CastingState.ACTIVE

        when {
            !connected -> (activity as? MainActivity)?.switchToLinkTab()
            !streaming -> requestStartMapCasting()
        }
    }

    private fun startMapCastingIfNeeded() {
        val sdk = com.motor.sdk.sender.ui.SenderUI.getSDKInstance() ?: return
        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        val castingState = castingStateManager?.getCurrentState() ?: CastingState.IDLE

        if (!sdk.isConnected()) return

        val streaming = sdk.isStreaming() || castingState == CastingState.ACTIVE
        if (!streaming) {
            requestStartMapCasting()
        }
    }

    private fun applyCast2DMapStyleIfNeeded() {
        val map = aMap ?: return
        runCatching {
            val ui = map.uiSettings
            ui.isRotateGesturesEnabled = false
            ui.isTiltGesturesEnabled = false

            val camera = map.cameraPosition
            val needReset = kotlin.math.abs(camera.tilt) > 0.5f || kotlin.math.abs(camera.bearing) > 0.5f
            if (needReset) {
                val newPos = com.amap.api.maps.model.CameraPosition(camera.target, camera.zoom, 0f, 0f)
                map.moveCamera(CameraUpdateFactory.newCameraPosition(newPos))
            }
        }
    }

    private fun createMapFrameProvider(): VideoFrameProvider {
        return VideoFrameProvider { targetWidth, targetHeight, onFrame ->
            val map = aMap
            if (map == null || !isAdded) {
                onFrame(null)
                return@VideoFrameProvider
            }

            val request = {
                runCatching {
                    applyCast2DMapStyleIfNeeded()
                    map.getMapScreenShot(object : com.amap.api.maps.AMap.OnMapScreenShotListener {
                        private var delivered = false

                        private fun deliver(bitmap: Bitmap?) {
                            if (delivered) return
                            delivered = true

                            if (bitmap == null || bitmap.isRecycled) {
                                onFrame(null)
                                return
                            }

                            if (bitmap.width == targetWidth && bitmap.height == targetHeight) {
                                onFrame(bitmap)
                                return
                            }

                            val dstW = targetWidth.coerceAtLeast(1)
                            val dstH = targetHeight.coerceAtLeast(1)

                            val srcW = bitmap.width.coerceAtLeast(1)
                            val srcH = bitmap.height.coerceAtLeast(1)
                            val srcAspect = srcW.toFloat() / srcH.toFloat()
                            val dstAspect = dstW.toFloat() / dstH.toFloat()

                            var cropX = 0
                            var cropY = 0
                            var cropW = srcW
                            var cropH = srcH

                            if (srcAspect > dstAspect) {
                                cropW = (srcH.toFloat() * dstAspect).toInt().coerceIn(1, srcW)
                                cropX = ((srcW - cropW) / 2).coerceAtLeast(0)
                            } else {
                                cropH = (srcW.toFloat() / dstAspect).toInt().coerceIn(1, srcH)
                                cropY = ((srcH - cropH) / 2).coerceAtLeast(0)
                            }

                            val matrix = Matrix().apply {
                                setScale(dstW.toFloat() / cropW.toFloat(), dstH.toFloat() / cropH.toFloat())
                            }

                            val out = runCatching {
                                Bitmap.createBitmap(bitmap, cropX, cropY, cropW, cropH, matrix, true)
                            }.getOrElse {
                                if (bitmap.isRecycled) {
                                    null
                                } else {
                                    Bitmap.createScaledBitmap(bitmap, dstW, dstH, true)
                                }
                            }

                            if (out != null && out !== bitmap && !bitmap.isRecycled) {
                                bitmap.recycle()
                            }

                            onFrame(out)
                        }

                        override fun onMapScreenShot(bitmap: Bitmap?) {
                            deliver(bitmap)
                        }

                        override fun onMapScreenShot(bitmap: Bitmap?, status: Int) {
                            deliver(bitmap)
                        }
                    })
                }.onFailure {
                    onFrame(null)
                }
            }

            if (Looper.myLooper() == Looper.getMainLooper()) {
                request()
            } else {
                searchHandler.post { request() }
            }
        }
    }

    // State to track if we are in background casting mode
    private var isBackgroundMode = false

    // Public method to start map casting from MainActivity
    fun startMapCasting() {
        startMapCastingIfNeeded()
    }
    
    /**
     * 进入后台投屏模式
     * 此时Fragment处于底层，保持正常不透明度以确保渲染
     */
    fun enterBackgroundCastingMode() {
        isBackgroundMode = true
        view?.let { v ->
            v.alpha = 1.0f // Keep opaque so it renders behind the top layer
            v.isClickable = false
            v.isFocusable = false
            // 隐藏除地图外的所有UI
            layoutSearchPage?.visibility = View.GONE
            layoutRoutePanel?.visibility = View.GONE
            layoutProjectionMode?.visibility = View.GONE
            positionLayout?.visibility = View.GONE
            zoomInBtn?.visibility = View.GONE
            zoomOutBtn?.visibility = View.GONE
            locationBtn?.visibility = View.GONE
            searchBar?.visibility = View.GONE
        }
    }
    
    /**
     * 退出后台投屏模式（进入正常前台模式）
     */
    fun exitBackgroundCastingMode() {
        isBackgroundMode = false
        view?.let { v ->
            v.alpha = 1.0f
            v.isClickable = true
            v.isFocusable = true
            // 恢复UI状态 (默认显示搜索页或当前状态)
            if (isNavigating) {
                layoutProjectionMode?.visibility = View.VISIBLE
            } else {
                layoutSearchPage?.visibility = View.VISIBLE
                searchBar?.visibility = View.VISIBLE
                zoomInBtn?.visibility = View.VISIBLE
                zoomOutBtn?.visibility = View.VISIBLE
                locationBtn?.visibility = View.VISIBLE
            }
        }
    }

    private fun requestStartMapCasting() {
        val sdk = com.motor.sdk.sender.ui.SenderUI.getSDKInstance()
        if (sdk?.isConnected() != true) {
            updateProjectionWarningUi()
            updateProjectionHintText(connected = false, streaming = false)
            return
        }

        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        val currentState = castingStateManager?.getCurrentState() ?: CastingState.IDLE

        if (currentState == CastingState.STARTING) {
            Toast.makeText(requireContext(), "正在启动投屏，请稍候...", Toast.LENGTH_SHORT).show()
            return
        }
        if (currentState == CastingState.ACTIVE) {
            return
        }

        castingStateManager?.updateState(CastingState.STARTING)
        Toast.makeText(requireContext(), "正在开启地图投送...", Toast.LENGTH_SHORT).show()

        applyCast2DMapStyleIfNeeded()
        val provider = createMapFrameProvider()
        sdk.startMapStreaming(provider, object : SenderSDK.StreamingCallback {
            override fun onStreamingStarted() {
                activity?.runOnUiThread {
                    castingStateManager?.updateState(CastingState.ACTIVE)
                    updateProjectionWarningUi()
                    updateProjectionHintText(connected = true, streaming = true)
                    Toast.makeText(requireContext(), "地图投送已启动", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onStreamingFailed(error: SDKError) {
                activity?.runOnUiThread {
                    castingStateManager?.updateState(CastingState.ERROR)
                    Toast.makeText(requireContext(), "地图投送启动失败: ${error.message}", Toast.LENGTH_LONG).show()
                    updateProjectionWarningUi()
                    updateProjectionHintText(connected = sdk.isConnected(), streaming = sdk.isStreaming())
                }
            }

            override fun onStreamingStopped() {
                activity?.runOnUiThread {
                    castingStateManager?.updateState(CastingState.IDLE)
                    updateProjectionWarningUi()
                    updateProjectionHintText(connected = sdk.isConnected(), streaming = false)
                }
            }

            override fun onDurationWarning(durationMs: Long) {
            }
        })
    }

    private fun updateProjectionWarningUi() {
        val sdk = com.motor.sdk.sender.ui.SenderUI.getSDKInstance()
        val castingStateManager = (activity as? MainActivity)?.getCastingStateManager()
        val castingState = castingStateManager?.getCurrentState() ?: CastingState.IDLE

        val connected = sdk?.isConnected() == true
        val streaming = sdk?.isStreaming() == true || castingState == CastingState.ACTIVE

        if (!connected) {
            projectionWarning.visibility = View.VISIBLE
            projectionWarningText.text = "未连接设备，仪表端无法显示导航"
            (projectionWarningAction as? TextView)?.text = "去连接"
            return
        }

        if (!streaming) {
            projectionWarning.visibility = View.VISIBLE
            projectionWarningText.text = "未开启地图投送，仪表端将无法显示地图"
            (projectionWarningAction as? TextView)?.text = "去开启"
            return
        }

        projectionWarning.visibility = View.GONE
    }
    
    private fun updateProjectionHintText(connected: Boolean, streaming: Boolean) {
        projectionTvCheckOnDash.text = when {
            !connected -> "请先连接设备"
            !streaming -> "请先开启地图投送"
            else -> "请在仪表端查看"
        }
    }

    private fun handleLocationSelection(name: String, address: String, lat: Double, lon: Double) {
        if (isSearchingForWaypoint) {
            // Add Waypoint
            pendingWaypoints.add(Location(lat, lon, name))
            updateWaypointsUI()
            
            // Hide Search
            val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            imm?.hideSoftInputFromWindow(etSearchInput.windowToken, 0)
            layoutSearchPage.visibility = View.GONE
            
            // Recalculate if we have start/end
            if (pendingEndLocation != null) {
                updateRoutePanelLoadingState()
                calculateDriveRoute()
            }
            
            isSearchingForWaypoint = false
        } else {
            // Set Destination
            saveSearchHistory(name, address, lat, lon)
            setDestinationAndPlanRoute(name, address, lat, lon)
        }
    }

    private fun setDestinationAndPlanRoute(name: String, address: String, lat: Double, lon: Double) {
        // Hide keyboard
        val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        imm?.hideSoftInputFromWindow(etSearchInput.windowToken, 0)

        layoutSearchPage.visibility = View.GONE
        layoutProjectionMode.visibility = View.GONE
        layoutRoutePanel.visibility = View.VISIBLE
        
        // Ensure top card is visible
        cvTopRouteCard.visibility = View.VISIBLE

        val myLocation = aMap?.myLocation
        pendingStartLocation = Location(
            myLocation?.latitude ?: 34.2341,
            myLocation?.longitude ?: 108.9402,
            "我的位置"
        )
        pendingEndLocation = Location(lat, lon, name)
        pendingDestinationName = name
        pendingDestinationAddress = address

        tvStartName.text = pendingStartLocation?.name ?: "我的位置"
        tvEndName.text = name
        
        pendingWaypoints.clear()
        updateWaypointsUI()

        // Pre-start casting to avoid delay when starting navigation
        startMapCastingIfNeeded()

        positionLayout.visibility = View.GONE

        aMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), 15f))

        routeIds = null
        selectedRouteIndex = 0
        updateRoutePanelLoadingState()
        calculateDriveRoute()
    }

    private fun updateWaypointsUI() {
        llWaypointsContainer.removeAllViews()
        
        pendingWaypoints.forEachIndexed { index, location ->
            val itemView = LayoutInflater.from(context).inflate(R.layout.layout_waypoint_item, llWaypointsContainer, false)
            val tvName = itemView.findViewById<TextView>(R.id.tv_waypoint_name)
            val btnRemove = itemView.findViewById<View>(R.id.btn_remove_waypoint)
            
            tvName.text = location?.name ?: "途经点 ${index + 1}"
            
            btnRemove.setOnClickListener {
                pendingWaypoints.removeAt(index)
                updateWaypointsUI()
                if (pendingEndLocation != null) {
                    updateRoutePanelLoadingState()
                    calculateDriveRoute()
                }
            }
            
            llWaypointsContainer.addView(itemView)
        }
        
        btnAddWaypoint.visibility = if (pendingWaypoints.size < 3) View.VISIBLE else View.GONE
    }

    private fun calculateDriveRoute() {
        val start = pendingStartLocation ?: return
        val end = pendingEndLocation ?: return
        val navi = aMapNavi
        if (navi == null) {
            Toast.makeText(context, "导航组件未初始化", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val sList = listOf(NaviLatLng(start.latitude, start.longitude))
            val eList = listOf(NaviLatLng(end.latitude, end.longitude))
            
            // Add Waypoint
            val wayPoints = mutableListOf<NaviLatLng>()
            pendingWaypoints.filterNotNull().forEach {
                wayPoints.add(NaviLatLng(it.latitude, it.longitude))
            }
            
            val strategy = runCatching {
                // Default strategy: Congestion=true, AvoidHighway=false, Cost=false, Highway=false, Multiple=true
                // User requested to remove "Avoid Highway" toggle, so we default to false (allow highway)
                aMapNavi?.strategyConvert(true, false, false, false, true)
            }.getOrNull() ?: com.amap.api.navi.enums.PathPlanningStrategy.DRIVING_DEFAULT
            navi.calculateDriveRoute(sList, eList, wayPoints, strategy)
        } catch (e: Throwable) {
            Toast.makeText(context, "路线规划失败", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateRoutePanelLoadingState() {
        hsvRouteCards.visibility = View.VISIBLE
        llRouteCardsContainer.visibility = View.VISIBLE
        tvRoute0Tag.text = "正在规划"
        tvRoute0Tag.setTextColor(Color.parseColor("#E0E0E0"))
        pbPlanning?.visibility = View.VISIBLE
        tvRoute0Time.text = "--"
        tvRoute0Distance?.text = "--"
        routeOption1.visibility = View.INVISIBLE
        routeOption2.visibility = View.INVISIBLE
        clearRoutePolylines()
        applyRouteSelection()
    }

    private fun selectRoute(index: Int) {
        val ids = routeIds ?: return
        if (index !in ids.indices) return
        selectedRouteIndex = index
        val routeId = ids[index]
        runCatching { aMapNavi?.selectRouteId(routeId) }
        applyRouteSelection()
        updateRouteTags()
        updatePolylineStyles()
        sendSelectedRoutePreviewToDash()
    }

    private fun applyRouteSelection() {
        val selectedColor = Color.parseColor("#3B85EE")
        val primaryColor = ContextCompat.getColor(requireContext(), R.color.black_text)
        val secondaryColor = ContextCompat.getColor(requireContext(), R.color.sdk_text_secondary)
        
        val options = listOf(routeOption0, routeOption1, routeOption2)

        fun apply(index: Int, tag: TextView, time: TextView, distance: TextView?) {
            val selected = index == selectedRouteIndex
            val color = if (selected) selectedColor else secondaryColor
            val timeColor = if (selected) selectedColor else primaryColor
            tag.setTextColor(color)
            time.setTextColor(timeColor)
            distance?.setTextColor(color)
            time.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (selected) 20f else 18f)
            
            val view = options.getOrNull(index)
            if (view != null) {
                 if (selected) {
                    view.setBackgroundResource(R.drawable.bg_route_option_selected)
                    view.elevation = 4f * resources.displayMetrics.density
                } else {
                    view.setBackgroundResource(R.drawable.bg_route_option_normal)
                    view.elevation = 2f * resources.displayMetrics.density
                }
            }
        }

        apply(0, tvRoute0Tag, tvRoute0Time, tvRoute0Distance)
        apply(1, tvRoute1Tag, tvRoute1Time, tvRoute1Distance)
        apply(2, tvRoute2Tag, tvRoute2Time, tvRoute2Distance)
    }

    private fun updateRouteTags() {
        val ids = routeIds ?: return
        val paths = aMapNavi?.naviPaths ?: return

        val selectedId = ids.getOrNull(selectedRouteIndex) ?: return
        val selectedPath = paths[selectedId] ?: return
        val selectedMinutes = (selectedPath.allTime / 60).toInt().coerceAtLeast(0)

        fun diffTag(routeIndex: Int): String {
            if (routeIndex !in ids.indices) return ""
            if (routeIndex == selectedRouteIndex) return "当前路线"
            val p = paths[ids[routeIndex]] ?: return ""
            val minutes = (p.allTime / 60).toInt().coerceAtLeast(0)
            val diff = minutes - selectedMinutes
            return when {
                diff < 0 -> "快${-diff}分钟"
                diff > 0 -> "慢${diff}分钟"
                else -> "相同"
            }
        }

        tvRoute0Tag.text = diffTag(0)
        tvRoute1Tag.text = diffTag(1)
        tvRoute2Tag.text = diffTag(2)
    }

    private fun sendSelectedRoutePreviewToDash() {
        val ids = routeIds ?: return
        val routeId = ids.getOrNull(selectedRouteIndex) ?: return
        val path = aMapNavi?.naviPaths?.get(routeId) ?: return
        val points = path.coordList?.map { Location(it.latitude, it.longitude) } ?: return
        runCatching { com.motor.sdk.sender.ui.SenderUI.getSDKInstance()?.sendRoute(points) }
    }

    private fun showRoutePlanningDialog() {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_route_planning, null)
        val etStart = dialogView.findViewById<EditText>(R.id.et_start)
        val etEnd = dialogView.findViewById<EditText>(R.id.et_end)
        
        etStart.setText(if (pendingStartLocation != null && pendingStartLocation!!.name != "我的位置") pendingStartLocation!!.name else "")
        etEnd.setText(pendingDestinationName ?: "")
        
        AlertDialog.Builder(context)
            .setTitle("搜索地点")
            .setView(dialogView)
            .setPositiveButton("搜索") { _, _ ->
                val startName = etStart.text.toString()
                val endName = etEnd.text.toString()
                if (endName.isNotEmpty()) {
                    resolveLocationsAndPlanRoute(startName, endName)
                } else {
                    Toast.makeText(context, "请输入目的地", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun resolveLocationsAndPlanRoute(startName: String, endName: String) {
        // Step 1: Resolve Start
        if (startName.isEmpty() || startName == "我的位置") {
            val myLocation = aMap?.myLocation
            if (myLocation != null) {
                pendingStartLocation = Location(myLocation.latitude, myLocation.longitude, "我的位置")
                resolveEndLocation(endName)
            } else {
                Toast.makeText(context, "无法获取当前位置，请检查权限", Toast.LENGTH_SHORT).show()
            }
        } else {
            val query = PoiSearch.Query(startName, "", "")
            query.pageSize = 1
            val poiSearch = PoiSearch(context, query)
            poiSearch.setOnPoiSearchListener(object : PoiSearch.OnPoiSearchListener {
                override fun onPoiSearched(result: PoiResult?, rCode: Int) {
                    if (rCode == 1000 && result != null && result.pois.isNotEmpty()) {
                        val poi = result.pois[0]
                        pendingStartLocation = Location(poi.latLonPoint.latitude, poi.latLonPoint.longitude, poi.title)
                        resolveEndLocation(endName)
                    } else {
                        Toast.makeText(context, "未找到起点: $startName", Toast.LENGTH_SHORT).show()
                    }
                }
                override fun onPoiItemSearched(p0: PoiItem?, p1: Int) {}
            })
            poiSearch.searchPOIAsyn()
        }
    }

    private fun resolveEndLocation(endName: String) {
        val query = PoiSearch.Query(endName, "", "")
        query.pageSize = 1
        val poiSearch = PoiSearch(context, query)
        poiSearch.setOnPoiSearchListener(object : PoiSearch.OnPoiSearchListener {
            override fun onPoiSearched(result: PoiResult?, rCode: Int) {
                if (rCode == 1000 && result != null && result.pois.isNotEmpty()) {
                    val poi = result.pois[0]
                    pendingEndLocation = Location(poi.latLonPoint.latitude, poi.latLonPoint.longitude, poi.title)
                    pendingDestinationName = poi.title
                    
                    // Show POI info in bottom sheet
                    showPoiInfo(poi)
                    
                    // Center map on destination
                    aMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(
                        LatLng(poi.latLonPoint.latitude, poi.latLonPoint.longitude), 15f))
                        
                } else {
                    Toast.makeText(context, "未找到终点: $endName", Toast.LENGTH_SHORT).show()
                }
            }
            override fun onPoiItemSearched(p0: PoiItem?, p1: Int) {}
        })
        poiSearch.searchPOIAsyn()
    }
    
    private fun showPoiInfo(poi: PoiItem) {
        positionLayout.visibility = View.VISIBLE
        tvPoiName.text = poi.title
        tvPoiAddress.text = poi.snippet
        pendingEndLocation = Location(poi.latLonPoint.latitude, poi.latLonPoint.longitude, poi.title)
        pendingDestinationName = poi.title
        pendingDestinationAddress = poi.snippet
    }
    
    private fun checkPermissions() {
        context?.let {
            val hasFine = ContextCompat.checkSelfPermission(it, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(it, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            
            if (hasFine || hasCoarse) {
                // Permission granted
            } else {
                requestLocationPermission()
            }
        }
    }
    
    private fun requestLocationPermission() {
        locationPermissionRequest.launch(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ))
    }
    
    private fun initMap() {
        val localMap = mapView.map
        if (localMap != null) {
            localMap.uiSettings.isMyLocationButtonEnabled = false // We use custom button
            localMap.uiSettings.isScrollGesturesEnabled = true
            localMap.uiSettings.isZoomGesturesEnabled = true
            localMap.uiSettings.isRotateGesturesEnabled = true
            localMap.uiSettings.isTiltGesturesEnabled = true
            localMap.isMyLocationEnabled = true
            aMap = localMap
        }
    }

    // 当前导航配置
    private var currentConfig: com.motor.sdk.sender.model.NavigationConfig? = null

    /**
     * 更新导航配置
     */
    fun updateConfig(config: com.motor.sdk.sender.model.NavigationConfig) {
        this.currentConfig = config
        // Logic to auto-start navi if config provided
    }

    private fun clearRoutePolylines() {
        routePolylineSets.values.forEach { set ->
            runCatching { set.outer.remove() }
            runCatching { set.inner.remove() }
        }
        routePolylineSets.clear()
        startMarker?.remove()
        endMarker?.remove()
        startMarker = null
        endMarker = null
    }

    private fun renderRoutePolylines(ids: IntArray, pathProvider: (Int) -> AMapNaviPath?) {
        // Clear existing polylines
        routePolylineSets.values.forEach { set ->
            runCatching { set.outer.remove() }
            runCatching { set.inner.remove() }
        }
        routePolylineSets.clear()
        
        // Clear existing markers
        startMarker?.remove()
        endMarker?.remove()
        
        if (ids.isEmpty()) return
        
        var boundsBuilder = LatLngBounds.Builder()
        var hasPoints = false
        
        // Draw each route
        // Reverse iteration so that route 0 (usually best) is drawn last (on top initially) 
        // but we manage zIndex explicitly in updatePolylineStyles
        for (i in ids.indices) {
            val routeId = ids[i]
            val path = pathProvider(routeId) ?: continue
            val coords = path.coordList ?: continue
            
            if (coords.isEmpty()) continue
            
            val points = coords.map { LatLng(it.latitude, it.longitude) }
            points.forEach { boundsBuilder.include(it) }
            hasPoints = true
            
            val isSelected = i == selectedRouteIndex

            val outerOptions = PolylineOptions()
                .addAll(points)
                .width(if (isSelected) 30f else 26f)
                .useGradient(false)
                .color(0xE6FFFFFF.toInt())
                .zIndex(if (isSelected) 19f else 9f)

            val innerOptions = PolylineOptions()
                .addAll(points)
                .width(if (isSelected) 20f else 16f)
                .useGradient(false)
                .color(if (isSelected) 0xFF00C853.toInt() else 0xFFB0BEC5.toInt())
                .zIndex(if (isSelected) 20f else 10f)

            val outer = aMap?.addPolyline(outerOptions)
            val inner = aMap?.addPolyline(innerOptions)
            if (outer != null && inner != null) {
                routePolylineSets[routeId] = RoutePolylineSet(outer = outer, inner = inner)
            } else {
                outer?.remove()
                inner?.remove()
            }
        }
        
        // Add Start/End Markers
        val start = pendingStartLocation
        val end = pendingEndLocation
        if (start != null && end != null) {
            addStartEndMarkers(LatLng(start.latitude, start.longitude), LatLng(end.latitude, end.longitude))
            boundsBuilder.include(LatLng(start.latitude, start.longitude))
            boundsBuilder.include(LatLng(end.latitude, end.longitude))
        }
        
        // Update styles to ensure correct zIndex and colors
        updatePolylineStyles()
        
        // Zoom to bounds
        if (hasPoints) {
            try {
                val bounds = boundsBuilder.build()
                aMap?.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    private fun updatePolylineStyles() {
        val ids = routeIds ?: return
        
        ids.forEachIndexed { index, routeId ->
            val set = routePolylineSets[routeId] ?: return@forEachIndexed
            val isSelected = index == selectedRouteIndex
            
            if (isSelected) {
                set.outer.color = 0xE6FFFFFF.toInt()
                set.outer.zIndex = 19f
                set.outer.width = 30f

                set.inner.color = 0xFF00C853.toInt()
                set.inner.zIndex = 20f
                set.inner.width = 20f
            } else {
                set.outer.color = 0xE6FFFFFF.toInt()
                set.outer.zIndex = 9f
                set.outer.width = 26f

                set.inner.color = 0xFFB0BEC5.toInt()
                set.inner.zIndex = 10f
                set.inner.width = 16f
            }
        }
    }
    
    private fun addStartEndMarkers(start: LatLng, end: LatLng) {
        // Start Marker
        startMarker = aMap?.addMarker(MarkerOptions()
            .position(start)
            .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN))
            .title("起点"))
            
        // End Marker
        endMarker = aMap?.addMarker(MarkerOptions()
            .position(end)
            .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED))
            .title("终点"))
    }

    private fun createNaviListener(): AMapNaviListener {
        return object : AMapNaviListener {
            override fun onNaviInfoUpdate(naviInfo: NaviInfo?) {
                if (naviInfo != null) {
                    val tbtData = TBTNavigation(
                        roadName = naviInfo.currentRoadName ?: "",
                        distance = naviInfo.pathRetainDistance,
                        turnIcon = naviInfo.iconType,
                        nextRoadName = naviInfo.nextRoadName ?: ""
                    )
                    com.motor.sdk.sender.SenderSDK.getInstance(requireContext()).sendNavigationData(tbtData)
                }
            }
            override fun onInitNaviFailure() {}
            override fun onInitNaviSuccess() {}
            override fun onStartNavi(type: Int) {}
            override fun onTrafficStatusUpdate() {}
            override fun onLocationChange(location: AMapNaviLocation?) {
                activity?.runOnUiThread {
                    location?.let { loc ->
                        val latLng = LatLng(loc.coord.latitude, loc.coord.longitude)
                        
                        // Create or update car marker
                        if (carMarker == null) {
                            carMarker = aMap?.addMarker(MarkerOptions()
                                .position(latLng)
                                .icon(BitmapDescriptorFactory.fromResource(R.drawable.mygps_car))
                                .anchor(0.5f, 0.5f)
                                .zIndex(20f))
                        }
                        
                        carMarker?.let { marker ->
                            marker.position = latLng
                            marker.rotateAngle = loc.bearing
                        }

                        // Cinematic camera follow: Zoom 18, Tilt 60, Follow Bearing
                        val cameraUpdate = CameraUpdateFactory.newCameraPosition(
                            com.amap.api.maps.model.CameraPosition(
                                latLng,
                                18f,
                                60f,
                                loc.bearing
                            )
                        )
                        aMap?.animateCamera(cameraUpdate, 500, null)
                    }
                }
            }
            override fun onGetNavigationText(text: String?) {}
            override fun onGetNavigationText(type: Int, text: String?) {}
            override fun onEndEmulatorNavi() {}
            override fun onArriveDestination() {}
            override fun onCalculateRouteFailure(errorInfo: Int) {
                activity?.runOnUiThread {
                    Toast.makeText(context, "路线规划失败", Toast.LENGTH_SHORT).show()
                    updateRoutePanelLoadingState()
                }
            }
            override fun onCalculateRouteFailure(result: AMapCalcRouteResult?) {
                activity?.runOnUiThread {
                    Toast.makeText(context, "路线规划失败", Toast.LENGTH_SHORT).show()
                    updateRoutePanelLoadingState()
                }
            }
            override fun onReCalculateRouteForYaw() {}
            override fun onReCalculateRouteForTrafficJam() {}
            override fun onArrivedWayPoint(id: Int) {}
            override fun onGpsOpenStatus(enabled: Boolean) {}
            override fun onGpsSignalWeak(weak: Boolean) {}
            override fun updateCameraInfo(infos: Array<out AMapNaviCameraInfo>?) {}
            override fun updateIntervalCameraInfo(info1: AMapNaviCameraInfo?, info2: AMapNaviCameraInfo?, interval: Int) {}
            override fun onServiceAreaUpdate(info: Array<out AMapServiceAreaInfo>?) {}
            override fun showCross(cross: AMapNaviCross?) {}
            override fun hideCross() {}
            override fun showModeCross(cross: AMapModelCross?) {}
            override fun hideModeCross() {}
            override fun showLaneInfo(laneInfos: Array<out AMapLaneInfo>?, laneBackgroundInfo: ByteArray?, laneRecommendedInfo: ByteArray?) {}
            override fun showLaneInfo(laneInfo: AMapLaneInfo?) {}
            override fun hideLaneInfo() {}
            override fun onCalculateRouteSuccess(ids: IntArray?) {
                activity?.runOnUiThread {
                    pbPlanning?.visibility = View.GONE
                    hsvRouteCards.visibility = View.VISIBLE
                    llRouteCardsContainer.visibility = View.VISIBLE
                    
                    if (ids == null || ids.isEmpty()) {
                        Toast.makeText(context, "未找到可用路线", Toast.LENGTH_SHORT).show()
                        updateRoutePanelLoadingState()
                        return@runOnUiThread
                    }

                    routeIds = ids
                    selectedRouteIndex = 0
                    runCatching { aMapNavi?.selectRouteId(ids[0]) }

                    val paths = aMapNavi?.naviPaths
                    val route0 = paths?.get(ids[0])
                    val route1 = ids.getOrNull(1)?.let { paths?.get(it) }
                    val route2 = ids.getOrNull(2)?.let { paths?.get(it) }

                    fun formatTime(seconds: Int): String {
                        val totalMinutes = (seconds / 60).coerceAtLeast(0)
                        val hours = totalMinutes / 60
                        val minutes = totalMinutes % 60
                        return if (hours > 0) "${hours}小时${minutes}分" else "${minutes}分"
                    }

                    fun formatDistance(distanceMeters: Int, lights: Int): String {
                        val km = distanceMeters / 1000.0
                        val kmText = if (km >= 10) String.format("%.0f公里", km) else String.format("%.1f公里", km)
                        return if (lights > 0) "$kmText 🚦$lights" else kmText
                    }

                    if (route0 != null) {
                        tvRoute0Time.text = formatTime(route0.allTime)
                        tvRoute0Distance?.text = formatDistance(route0.allLength, route0.trafficLightCount)
                    }

                    if (route1 != null) {
                        routeOption1.visibility = View.VISIBLE
                        tvRoute1Time.text = formatTime(route1.allTime)
                        tvRoute1Distance?.text = formatDistance(route1.allLength, route1.trafficLightCount)
                    } else {
                        routeOption1.visibility = View.INVISIBLE
                    }

                    if (route2 != null) {
                        routeOption2.visibility = View.VISIBLE
                        tvRoute2Time.text = formatTime(route2.allTime)
                        tvRoute2Distance?.text = formatDistance(route2.allLength, route2.trafficLightCount)
                    } else {
                        routeOption2.visibility = View.INVISIBLE
                    }

                    applyRouteSelection()
                    updateRouteTags()
                    paths?.let { p -> renderRoutePolylines(ids) { routeId -> p[routeId] } }
                    sendSelectedRoutePreviewToDash()
                }
            }
            override fun onCalculateRouteSuccess(result: AMapCalcRouteResult?) {}
            override fun notifyParallelRoad(parallelRoadType: Int) {}
            override fun OnUpdateTrafficFacility(trafficFacilityInfos: Array<out AMapNaviTrafficFacilityInfo>?) {}
            override fun OnUpdateTrafficFacility(trafficFacilityInfo: AMapNaviTrafficFacilityInfo?) {}
            override fun updateAimlessModeStatistics(aimLessModeStat: AimLessModeStat?) {}
            override fun updateAimlessModeCongestionInfo(aimLessModeCongestionInfo: AimLessModeCongestionInfo?) {}
            override fun onPlayRing(type: Int) {}
            override fun onNaviRouteNotify(data: AMapNaviRouteNotifyData?) {}
        }
    }
}
