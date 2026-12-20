package com.rnmapbox.rnmbx.components.mapview

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Region
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.View.OnLayoutChangeListener
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.lifecycle.Lifecycle
import com.facebook.react.bridge.*
import com.mapbox.android.gestures.*
import com.mapbox.bindgen.Value
import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.Point
import com.mapbox.common.MapboxCommonSettings
import com.mapbox.common.SettingsServiceFactory
import com.mapbox.common.SettingsServiceStorageType
import com.mapbox.maps.*
import com.mapbox.maps.debugoptions.MapViewDebugOptions
import com.mapbox.maps.extension.localization.localizeLabels
import com.mapbox.maps.extension.observable.eventdata.MapLoadingErrorEventData
import com.mapbox.maps.extension.observable.eventdata.RenderFrameFinishedEventData
import com.mapbox.maps.extension.style.expressions.generated.Expression
import com.mapbox.maps.extension.style.layers.Layer
import com.mapbox.maps.extension.style.layers.generated.*
import com.mapbox.maps.extension.style.layers.getLayer
import com.mapbox.maps.extension.style.layers.properties.generated.ProjectionName
import com.mapbox.maps.extension.style.layers.properties.generated.Visibility
import com.mapbox.maps.extension.style.projection.generated.Projection
import com.mapbox.maps.extension.style.projection.generated.setProjection
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.compass.R as CR
import com.mapbox.maps.plugin.delegates.MapPluginProviderDelegate
import com.mapbox.maps.plugin.delegates.listeners.*
import com.mapbox.maps.plugin.gestures.*
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar
import com.mapbox.maps.viewannotation.ViewAnnotationManager
import com.rnmapbox.rnmbx.R
import com.rnmapbox.rnmbx.components.AbstractMapFeature
import com.rnmapbox.rnmbx.components.RemovalReason
import com.rnmapbox.rnmbx.components.annotation.RNMBXMarkerView
import com.rnmapbox.rnmbx.components.annotation.RNMBXMarkerViewManager
import com.rnmapbox.rnmbx.components.annotation.RNMBXPointAnnotation
import com.rnmapbox.rnmbx.components.camera.RNMBXCamera
import com.rnmapbox.rnmbx.components.images.RNMBXImages
import com.rnmapbox.rnmbx.components.location.LocationComponentManager
import com.rnmapbox.rnmbx.components.location.RNMBXNativeUserLocation
import com.rnmapbox.rnmbx.components.mapview.helpers.CameraChangeReason
import com.rnmapbox.rnmbx.components.mapview.helpers.CameraChangeTracker
import com.rnmapbox.rnmbx.components.styles.layers.RNMBXLayer
import com.rnmapbox.rnmbx.components.styles.light.RNMBXLight
import com.rnmapbox.rnmbx.components.styles.sources.RNMBXSource
import com.rnmapbox.rnmbx.components.styles.terrain.RNMBXTerrain
import com.rnmapbox.rnmbx.events.CameraChangeEvent
import com.rnmapbox.rnmbx.events.IEvent
import com.rnmapbox.rnmbx.events.MapChangeEvent
import com.rnmapbox.rnmbx.events.MapClickEvent
import com.rnmapbox.rnmbx.events.constants.EventTypes
import com.rnmapbox.rnmbx.utils.*
import com.rnmapbox.rnmbx.utils.extensions.toReadableArray
import java.util.*
import java.util.concurrent.CopyOnWriteArraySet

import com.rnmapbox.rnmbx.components.annotation.RNMBXPointAnnotationCoordinator
import com.rnmapbox.rnmbx.components.annotation.RNMBXPointAnnotationManagerView
import com.rnmapbox.rnmbx.components.images.ImageManager
import com.rnmapbox.rnmbx.components.images.Subscription
import com.rnmapbox.rnmbx.utils.extensions.toStringKeyPairs

import com.rnmapbox.rnmbx.v11compat.event.*
import com.rnmapbox.rnmbx.v11compat.image.ImageHolder
import com.rnmapbox.rnmbx.v11compat.image.toImageHolder
import com.rnmapbox.rnmbx.v11compat.feature.*
import com.rnmapbox.rnmbx.v11compat.mapboxmap.*
import com.rnmapbox.rnmbx.v11compat.ornamentsettings.*
import org.json.JSONException
import org.json.JSONObject


fun <T> MutableList<T>.removeIf21(predicate: (T) -> Boolean): Boolean {
    var removed = false
    val iterator = this.iterator()
    while (iterator.hasNext()) {
        val element = iterator.next()
        if (predicate(element)) {
            iterator.remove()
            removed = true
        }
    }
    return removed
}

data class OrnamentSettings(
    var enabled : Boolean? = false,
    var margins: ReadableMap? =null,
    var position: Int = -1
)

enum class MapGestureType {
    Move,Scale,Rotate,Fling,Shove
}

fun interface Cancelable {
    fun cancel()
}

/** Called right before `<Camera>` moves the map, but not for its `defaultSettings` or for user gestures. */
fun interface OnCameraWillMoveMapListener {
    fun onCameraWillMoveMap(mapView: RNMBXMapView)
}

// RNMBXLifeCycle is now provided by lifecycle-compat layer

data class FeatureEntry(val feature: AbstractMapFeature?, val view: View?, var addedToMap: Boolean = false) {

}

typealias Factory = (impl: String, RNMBXMapView) -> MapView?;

/**
 * A map owned by native code, e.g. a `MapSurface` on a car screen: `RNMBXMapView` adds its children to it but doesn't
 * load a style, change its ornaments or gestures, or destroy it. `mapView` is null if the map isn't drawn by a `MapView`.
 */
class RNMBXExternalMap(val mapboxMap: MapboxMap, val plugins: MapPluginProviderDelegate, val mapView: MapView? = null) {
    private val mapViews = mutableSetOf<RNMBXMapView>()

    internal fun attach(mapView: RNMBXMapView) {
        mapViews.add(mapView)
    }

    internal fun detach(mapView: RNMBXMapView) {
        mapViews.remove(mapView)
    }

    /**
     * Call before destroying the map, so the `RNMBXMapView`s showing it remove their children while it's still alive,
     * not when React unmounts them later.
     */
    fun invalidate() {
        val mapViews = mapViews.toList()
        this.mapViews.clear()
        mapViews.forEach { it.releaseMap() }
    }
}

/** Returning null, e.g. for a map that no longer exists, leaves the `RNMBXMapView` without a map until it's remounted. */
typealias ExternalMapFactory = (impl: String, RNMBXMapView) -> RNMBXExternalMap?;

public class RNMBXMapViewFactory {
    companion object {
        var factories = mutableMapOf<String,Factory>();
        var externalMapFactories = mutableMapOf<String,ExternalMapFactory>();

        fun register(impl: String, factory: Factory) {
            factories.put(impl.substringBefore(":"), factory);
        }

        fun registerExternalMap(impl: String, factory: ExternalMapFactory) {
            externalMapFactories.put(impl.substringBefore(":"), factory);
        }

        fun getExternalMap(impl: String): ExternalMapFactory? {
            return externalMapFactories.get(impl.substringBefore(":"));
        }

        @Deprecated("Use register", ReplaceWith("register(impl, factory)"))
        fun regiser(impl: String, factory: Factory) = register(impl, factory)

        fun get(impl: String): Factory? {
            return factories.get(impl.substringBefore(":"));
        }
    }
}

open class RNMBXMapView(private val mContext: Context, var mManager: RNMBXMapViewManager, options: MapInitOptions?) : FrameLayout(mContext), OnMapClickListener, OnMapLongClickListener, OnLayoutChangeListener {
    /**
     * `PointAnnotations` are rendered to a canvas, but the React Native `Image` component is
     * implemented on top of Fresco (https://frescolib.org), which does not load images for
     * views not attached to the window. This provides an offscreen view where views can
     * be rendered to the canvas before being added as annotations.
     */
    public var offscreenAnnotationViewContainer: ViewGroup? = null


    public var imageManager = ImageManager()

    private val mSources: MutableMap<String, RNMBXSource<*>>
    private val mImages: MutableList<RNMBXImages>
    val pointAnnotationCoordinators = mutableListOf<RNMBXPointAnnotationCoordinator>()
    private var pointAnnotationGesturesInited = false

    var defaultPointAnnotationManagerView: RNMBXPointAnnotationManagerView? = null

    private fun ensurePointAnnotationGestures() {
        if (pointAnnotationGesturesInited) return
        val gesturesPlugin: GesturesPlugin = mapPlugins.gestures
        gesturesPlugin.removeOnMapClickListener(this)
        gesturesPlugin.removeOnMapLongClickListener(this)
        gesturesPlugin.addOnMapClickListener(this)
        gesturesPlugin.addOnMapLongClickListener(this)
        pointAnnotationGesturesInited = true
    }

    fun registerPointAnnotationCoordinator(coordinator: RNMBXPointAnnotationCoordinator) {
        ensurePointAnnotationGestures()
        if (!pointAnnotationCoordinators.contains(coordinator)) {
            pointAnnotationCoordinators.add(coordinator)
        }
    }

    fun unregisterPointAnnotationCoordinator(coordinator: RNMBXPointAnnotationCoordinator) {
        pointAnnotationCoordinators.remove(coordinator)
    }

    private val cameraWillMoveMapListeners = CopyOnWriteArraySet<OnCameraWillMoveMapListener>()

    /**
     * Lets native code driving the same map, such as a navigation camera, yield when `<Camera>` moves it.
     * The listener is held strongly until removed.
     */
    fun addOnCameraWillMoveMapListener(listener: OnCameraWillMoveMapListener): Cancelable {
        cameraWillMoveMapListeners.add(listener)
        return Cancelable { removeOnCameraWillMoveMapListener(listener) }
    }

    fun removeOnCameraWillMoveMapListener(listener: OnCameraWillMoveMapListener) {
        cameraWillMoveMapListeners.remove(listener)
    }

    internal fun cameraWillMoveMap() {
        cameraWillMoveMapListeners.forEach { it.onCameraWillMoveMap(this) }
    }

    public val pointAnnotations: RNMBXPointAnnotationCoordinator by lazy {
        val result = RNMBXPointAnnotationCoordinator(mapPlugins)
        registerPointAnnotationCoordinator(result)
        result
    }
    private var mProjection: ProjectionName = ProjectionName.MERCATOR
    private var mLocaleString: String? = null
    private var mLocaleLayerIds: List<String>? = null
    private var languageRejectionSubscription: com.mapbox.common.Cancelable? = null
    /** Rejection already warned about, so each map logs it once instead of once per failed source */
    private var warnedLanguageRejection: String? = null
    private var mStyleURL: String? = null
    val isDestroyed = false
    private var mCamera: RNMBXCamera? = null
    private val mFeatures = mutableListOf<FeatureEntry>()
    private var mQueuedFeatures: MutableList<AbstractMapFeature>? = ArrayList()
    private val mCameraChangeTracker = CameraChangeTracker()
    private var mPreferredFrameRate: Int? = null
    private var mMaxPitch: Double? = null
    private var mMinPitch: Double? = null
    private lateinit var mMap: MapboxMap

    private lateinit var mMapView: MapView
    private var mExternalMap: RNMBXExternalMap? = null
    private var mapReleased = false
    private var mapUnavailable = false
    val isInitialized: Boolean
        get() = this::mMap.isInitialized

    /** False if the map comes from an `ExternalMapFactory`. */
    val ownsMap: Boolean
        get() = mExternalMap == null

    /** The map's plugins (gestures, location, viewport, annotations), with or without a `MapView`. */
    val mapPlugins: MapPluginProviderDelegate
        get() = mExternalMap?.plugins ?: mMapView

    var savedStyle: Style? = null
        private set

    /** Whether `gestureSettings.pinchPanEnabled` is set, so it must not be overridden temporarily. */
    var pinchPanEnabledSetByApp = false

    private var styleLoaded = false

    private var mHandledMapChangedEvents: HashSet<String>? = null
    private var mLocationComponentManager: LocationComponentManager? = null
    var tintColor: Int? = null
        private set

    private var wasGestureActive = false
    private var isGestureActive = false
    private val startupCameraEvents = object {
        private var isReady = false
        private var hasPendingChange = false

        fun onCameraChanged() {
            if (!isReady) {
                hasPendingChange = true
                return
            }
            sendCameraChangedEvents()
        }

        fun markReady() {
            if (isReady) return
            isReady = true
            if (hasPendingChange) {
                hasPendingChange = false
                sendCameraChangedEvents()
            }
        }
    }

    var mapViewImpl: String? = null

    /** Null before the map is created, and for an external map that isn't drawn by a `MapView` (e.g. a car screen `MapSurface`). */
    val mapView: MapView?
        get() = if (mExternalMap != null) mExternalMap?.mapView else if (this::mMapView.isInitialized) mMapView else null

    val viewAnnotationManager: ViewAnnotationManager?
        get() = mapView?.viewAnnotationManager

    var requestDisallowInterceptTouchEvent: Boolean = false
        set(value) {
            val oldValue = field
            field = value
            updateRequestDisallowInterceptTouchEvent(oldValue, value)
        }

    var deselectAnnotationOnTap = false

    fun getMapboxMap(): MapboxMap {
        return mMap
    }

    override fun setId(id: Int) {
        super.setId(id)
        mManager.tagAssigned(id)
    }

    private fun styleLoaded(style: Style) {
        savedStyle = style
        styleLoaded = true
        if (ownsMap) {
            setUpImage(style)
            mCompassImage?.let { name -> style.getStyleImage(name)?.let { setCompassImage(it) } }
        }
        addFeaturesToMap(true)
        if (ownsMap) {
            applyLocalizeLabels()
            applyStyleGlyphURL()
            style.setProjection(Projection(mProjection))
        }
    }

    private fun setupEvents(map: MapboxMap) {
       map.addOnRenderFrameFinishedListener(
           object: OnRenderFrameFinishedListener {
               override fun onRenderFrameFinished(eventData: RenderFrameFinishedEventData) {
                   handleMapChangedEvent(EventTypes.DID_FINISH_RENDERING_FRAME_FULLY)
               }
           }
       )
    }

    // the map-loading-error subscription, cancelled when the view is dropped
    private var mapLoadingErrorSubscription: com.mapbox.common.Cancelable? = null

    private fun onMapReady(map: MapboxMap) {
        map.getStyle(object : Style.OnStyleLoaded {
            override fun onStyleLoaded(style: Style) {
                styleLoaded(style)
            }
        })
        if (!ownsMap) {
            map.addOnStyleLoadedListener(OnStyleLoadedListener { reAddFeaturesIfStyleReplaced() })
        }
        val _this = this

        map.addOnCameraChangeListener(OnCameraChangeListener { cameraChangedEventData ->
            startupCameraEvents.onCameraChanged()
        })

        map.addOnMapIdleListener(OnMapIdleListener { mapIdleEventData ->
            sendRegionDidChangeEvent()
            handleMapChangedEvent(EventTypes.MAP_IDLE);
        })

        val gesturesPlugin: GesturesPlugin = mapPlugins.gestures
        gesturesPlugin.addOnMapLongClickListener(_this)
        gesturesPlugin.addOnMapClickListener(_this)

        gesturesPlugin.addOnFlingListener(object: OnFlingListener {
            override fun onFling() {
                mapGesture(MapGestureType.Fling, true)
            }
        })

        gesturesPlugin.addOnShoveListener(object: OnShoveListener {
            override fun onShove(detector: ShoveGestureDetector) {
                mapGesture(MapGestureType.Shove, detector)
            }

            override fun onShoveBegin(detector: ShoveGestureDetector) {
                mapGestureBegin(MapGestureType.Shove, detector)
            }

            override fun onShoveEnd(detector: ShoveGestureDetector) {
                mapGestureEnd(MapGestureType.Shove, detector)
            }
        })

        gesturesPlugin.addOnScaleListener(object: OnScaleListener{
            override fun onScale(detector: StandardScaleGestureDetector) {
                mapGesture(MapGestureType.Scale, detector)
            }
            override fun onScaleBegin(detector: StandardScaleGestureDetector) {
                mapGestureBegin(MapGestureType.Scale, detector)
            }
            override fun onScaleEnd(detector: StandardScaleGestureDetector) {
                mapGestureEnd(MapGestureType.Scale, detector)
            }
        })

        gesturesPlugin.addOnRotateListener(object: OnRotateListener{
            override fun onRotate(detector: RotateGestureDetector) {
                mapGesture(MapGestureType.Rotate, detector)
            }
            override fun onRotateBegin(detector: RotateGestureDetector) {
                mapGestureBegin(MapGestureType.Rotate, detector)
            }
            override fun onRotateEnd(detector: RotateGestureDetector) {
                mapGestureEnd(MapGestureType.Rotate, detector)
            }
        })

        gesturesPlugin.addOnMoveListener(object : OnMoveListener {
            override fun onMoveBegin(moveGestureDetector: MoveGestureDetector) {
                mapGestureBegin(MapGestureType.Move, moveGestureDetector)
            }

            override fun onMove(moveGestureDetector: MoveGestureDetector): Boolean {
                return mapGesture(MapGestureType.Move, moveGestureDetector)
            }

            override fun onMoveEnd(moveGestureDetector: MoveGestureDetector) {
                mapGestureEnd(MapGestureType.Move, moveGestureDetector)
            }
        })

        // `MapboxMap.subscribe(observer, events)` is an empty shim in the v11 compat layer, so it never
        // delivered MAP_LOADING_ERROR. The payload matches iOS: `{ error, type, tileId?, sourceId? }`,
        // where `type` is the SDK's error kind (style | sprite | source | glyphs | tile).
        mapLoadingErrorSubscription?.cancel()
        mapLoadingErrorSubscription = map.subscribeMapLoadingError { error ->
            Logger.e(LOG_TAG, String.format("Map load failed: %s", error.message))
            val payload = writableMapOf("error" to error.message, "type" to error.type.name.lowercase())
            error.sourceId?.let { payload.putString("sourceId", it) }
            error.tileId?.let { payload.putString("tileId", String.format("x:%d y:%d z:%d", it.x, it.y, it.z.toInt())) }
            val event = MapChangeEvent(this, EventTypes.MAP_LOADING_ERROR, payload)
            mManager.handleEvent(event)
        }
    }

    fun<T> mapGestureBegin(type:MapGestureType, gesture: T) {
        isGestureActive = true
        mCameraChangeTracker.setReason(CameraChangeReason.USER_GESTURE)
        handleMapChangedEvent(EventTypes.REGION_WILL_CHANGE)
    }
    fun<T> mapGesture(type: MapGestureType, gesture: T): Boolean {
        mCameraChangeTracker.setReason(CameraChangeReason.USER_GESTURE)
        handleMapChangedEvent(EventTypes.REGION_IS_CHANGING)
        return false
    }
    fun<T> mapGestureEnd(type: MapGestureType, gesture: T) {
        isGestureActive = false
    }

    fun init() {
        // Required for rendering properly in Android Oreo
        viewTreeObserver.dispatchOnGlobalLayout()
    }

    fun getStyle(onStyleLoaded: Style.OnStyleLoaded) {
        if (mMap == null) {
            return
        }
        mMap.getStyle(onStyleLoaded)
    }

    // region Features
    fun addFeature(childView: View?, childPosition: Int) {
        var feature: AbstractMapFeature? = null
        if (childView is RNMBXSource<*>) {
            val source = childView
            mSources[source.iD.toString()] = source
            feature = childView as AbstractMapFeature?
        } else if (childView is RNMBXImages) {
            mImages.add(childView)
            feature = childView
        } else if (childView is RNMBXLight) {
            feature = childView
        } else if (childView is RNMBXTerrain) {
            feature = childView as AbstractMapFeature?
        } else if (childView is RNMBXNativeUserLocation) {
            feature = childView
        } else if ((childView is RNMBXPointAnnotation || childView is RNMBXMarkerView) && mapView == null) {
            Logger.w(LOG_TAG, "${childView.javaClass.simpleName} needs a MapView, the ${mapViewImpl} map has none; it isn't shown")
        } else if (childView is RNMBXPointAnnotation) {
            val annotation = childView
            pointAnnotations.add(annotation)
            feature = childView
        } else if (childView is RNMBXMarkerView) {
            feature = childView
        } else if (childView is RNMBXCamera) {
            mCamera = childView
            feature = childView
        } else if (childView is RNMBXLayer<*>) {
            feature = childView as AbstractMapFeature?
        } else if (childView is AbstractMapFeature) {
            feature = childView as AbstractMapFeature
        } else if (childView is ViewGroup) {
            val children = childView
            Logger.w(LOG_TAG, "Adding non map components:${children.javaClass.name} as a child of a map is deprecated!")
            //for (i in 0 until children.childCount) {
            //    addView(children.getChildAt(i), childPosition)
            //}
        }

        val addToMap = !mapReleased && (styleLoaded || (feature?.requiresStyleLoad == false))

        var entry = FeatureEntry(feature, childView, false)
        if (addToMap) {
            feature?.addToMap(this)
            entry.addedToMap = true
        }
        mFeatures.add(childPosition, entry);
    }

    fun removeFeatureAt(childPosition: Int) {
        val entry = mFeatures[childPosition]
        val feature = entry.feature
        if (feature is RNMBXSource<*>) {
            mSources.remove(feature.iD)
        } else if (feature is RNMBXPointAnnotation) {
            val annotation = feature
            pointAnnotations.remove(annotation)
        } else if (feature is RNMBXImages) {
            mImages.remove(feature)
        }
        if (entry.addedToMap) {
            if (feature?.removeFromMap(this, RemovalReason.VIEW_REMOVAL) == true) {
                entry.addedToMap = false
            }
        }
        mFeatures.removeAt(childPosition)
    }

    val featureCount: Int
        get() = mFeatures.size

    fun getFeatureAt(i: Int): View? {
        return mFeatures[i].view
    }

    fun removeAllFeatureFromMap(reason: RemovalReason) {
        mFeatures.forEach {
            if (it.feature?.removeFromMap(this, reason) == true) {
                it.addedToMap = false
            }
        }
    }
    // endregion

    fun sendRegionChangeEvent(isAnimated: Boolean) {
        val didChangeEvent = MapChangeEvent(this, EventTypes.REGION_DID_CHANGE,
                makeRegionPayload(isAnimated))
        mManager.handleEvent(didChangeEvent)
        mCameraChangeTracker.setReason(CameraChangeReason.NONE)
    }

    private fun removeAllFeaturesFromMap(reason: RemovalReason) {
        mFeatures.forEach { it ->
            if (it.feature?.removeFromMap(this, reason) == true) {
                it.addedToMap = false
            }
        }
    }

    /** The owner of an external map can load another style, which drops the sources and layers added to it. */
    private fun reAddFeaturesIfStyleReplaced() {
        if (!styleLoaded) return
        val style = mMap.getStyle() ?: return
        val replaced = mFeatures.any {
            it.addedToMap && when (val feature = it.feature) {
                is RNMBXSource<*> -> feature.iD?.let { id -> !style.styleSourceExists(id) } ?: false
                is RNMBXLayer<*> -> feature.iD?.let { id -> !style.styleLayerExists(id) } ?: false
                else -> false
            }
        }
        if (replaced) {
            removeAllFeaturesFromMap(RemovalReason.STYLE_CHANGE)
            styleLoaded(style)
        }
    }

    private fun addFeaturesToMap(styleLoaded: Boolean = false) {
        mFeatures.forEach {
            if (!it.addedToMap) {
                if (styleLoaded || it.feature?.requiresStyleLoad == false) {
                    it.feature?.addToMap(this)
                    it.addedToMap = true
                }
            }
        }
    }


    private val allTouchableSources: List<RNMBXSource<*>>
        private get() {
            val sources: MutableList<RNMBXSource<*>> = ArrayList()
            for (key in mSources.keys) {
                val source = mSources[key]
                if (source != null && source.hasPressListener()) {
                    sources.add(source)
                }
            }
            return sources
        }

    private fun getTouchableSourceWithHighestZIndex(sources: List<RNMBXSource<*>>?): RNMBXSource<*>? {
        if (sources == null || sources.size == 0) {
            return null
        }
        if (sources.size == 1) {
            return sources[0]
        }
        val layerToSourceMap: MutableMap<String, RNMBXSource<*>> = HashMap()
        for (source in sources) {
            val layerIDs: Array<out String>? = source.layerIDs.toTypedArray()
            if (layerIDs != null) {
                for (layerID in layerIDs) {
                    layerToSourceMap[layerID] = source
                }
            }
        }
        val mapboxLayers = mMap?.getStyle()?.styleLayers
        if (mapboxLayers != null) {
            for (i in mapboxLayers.indices.reversed()) {
                val mapboxLayer = mapboxLayers[i]
                val layerID = mapboxLayer.id
                if (layerToSourceMap.containsKey(layerID)) {
                    return layerToSourceMap[layerID]
                }
            }
        }
        return null
    }

    fun isJSONValid(test: String?): Boolean {
        if (test == null) {
            return false
        }
        try {
            JSONObject(test)
        } catch (ex: JSONException) {
            return false
        }
        return true
    }

    // region properties
    var surfaceView: Boolean? = null
    var transparent: Boolean = false

    enum class Property(val _apply: (RNMBXMapView) -> Unit) : PropertyUpdaterWithName<RNMBXMapView> {
        PROJECTION(RNMBXMapView::applyProjection),
        LOCALIZE_LABELS(RNMBXMapView::applyLocalizeLabels),
        STYLE_URL(RNMBXMapView::applyStyleURL),
        ATTRIBUTION(RNMBXMapView::applyAttribution),
        LOGO(RNMBXMapView::applyLogo),
        SCALEBAR(RNMBXMapView::applyScaleBar),
        COMPASS(RNMBXMapView::applyCompass),
        MAX_PITCH(RNMBXMapView::applyMaxPitch),
        MIN_PITCH(RNMBXMapView::applyMinPitch),
        SYMBOL_SCALE_BEHAVIOR(RNMBXMapView::applySymbolScaleBehavior),
        STYLE_GLYPH_URL(RNMBXMapView::applyStyleGlyphURL),
        DEBUG_OPTIONS(RNMBXMapView::applyDebugOptions),;

        override fun apply(mapView: RNMBXMapView) {
           _apply(mapView)
        }
    }

    val changes = PropertyChanges<RNMBXMapView>();

    var withMapWaiters = mutableListOf<()->Unit>();
    fun withMap(callback: (map: MapboxMap) -> Unit) {
        if (mapUnavailable) return
        if (! this::mMap.isInitialized) {
            withMapWaiters.add { callback(mMap) }
        } else {
            callback(mMap)
        }
    }

    /** Not called for an external map without a `MapView`. */
    fun withMapView(callback: (map: MapView) -> Unit) {
        if (mapUnavailable) return
        if (! this::mMap.isInitialized) {
            withMapWaiters.add { mapView?.let(callback) }
        } else {
            mapView?.let(callback)
        }
    }
    fun applyAllChanges() {
        if (! this::mMap.isInitialized && !mapUnavailable) {
            createMap()
            if (!mapUnavailable) withMapWaiters.forEach { it() }
            withMapWaiters.clear()
        }
        if (mapUnavailable) {
            changes.changes.clear()
        } else if (ownsMap) {
            changes.apply(this)
        } else {
            // The owner styles the map; props like styleURL and the ornaments don't apply.
            changes.changes.clear()
        }
    }


    fun setReactProjection(projection: ProjectionName) {
        if (projection != null) {
            mProjection = projection
        }
        changes.add(Property.PROJECTION)
    }

    fun applyProjection() {
        if (mMap != null) {
            mMap.getStyle()?.setProjection(Projection(mProjection))
        }
    }

    fun applyLocalizeLabels() {
        val localeStr = mLocaleString
        if (localeStr != null) {
            // The localization extension throws for the Standard style and Locale.Builder for a malformed tag
            try {
                val locale = if (localeStr == "current") Locale.getDefault() else Locale.Builder()
                    .setLanguageTag(localeStr).build()
                savedStyle?.localizeLabels(locale, mLocaleLayerIds)
            } catch (e: RuntimeException) {
                Logger.w(LOG_TAG, "localizeLabels: ${e.message} Use Mapbox.setLanguage to localize all styles.")
            }
        }
    }
    /** The tile API answers HTTP 400 to a language set by `Mapbox.setLanguage` that it can't parse, and then no tiles load */
    private fun warnIfLanguageRejected(error: MapLoadingError) {
        if ((error.type != MapLoadingErrorType.SOURCE && error.type != MapLoadingErrorType.TILE) ||
            !error.message.contains("status code 400") ||
            SettingsServiceFactory.getInstance(SettingsServiceStorageType.PERSISTENT).has(MapboxCommonSettings.LANGUAGE).value != true ||
            warnedLanguageRejection == error.message) {
            return
        }
        warnedLanguageRejection = error.message
        Logger.w(LOG_TAG, "Mapbox rejected the language set with Mapbox.setLanguage: ${error.message}")
    }

    fun setReactLocalizeLabels(localeStr: String?, layerIds: List<String>?) {
        mLocaleString = localeStr
        mLocaleLayerIds = layerIds
        changes.add(Property.LOCALIZE_LABELS)
    }

    private var mStyleGlyphURL: String? = null

    fun setReactStyleGlyphURL(url: String?) {
        mStyleGlyphURL = url
        changes.add(Property.STYLE_GLYPH_URL)
    }

    @OptIn(MapboxExperimental::class)
    fun applyStyleGlyphURL() {
        val url = mStyleGlyphURL ?: return
        savedStyle?.setStyleGlyphURL(url)
    }

    private var mDebugOptions: Set<MapViewDebugOptions> = emptySet()

    fun setReactDebugOptions(names: List<String>) {
        mDebugOptions = names.mapNotNull { name ->
            val option = debugOptionsByName[name]
            if (option == null) {
                Logger.w(LOG_TAG, "debugOptions: unknown option $name, ignored")
            }
            option
        }.toSet()
        changes.add(Property.DEBUG_OPTIONS)
    }

    private fun applyDebugOptions() {
        mapView?.debugOptions = mDebugOptions
        // The camera and padding options add views to the MapView
        workaroundToRelayoutChildOfMapView()
    }

    fun setReactPreferredFramesPerSecond(preferredFramesPerSecond: Int) {
        if (ownsMap && this::mMapView.isInitialized) {
            mMapView.setMaximumFps(preferredFramesPerSecond)
        }
    }

    private var mSymbolScaleBehavior: SymbolScaleBehavior? = null

    fun setReactSymbolScaleBehavior(behavior: SymbolScaleBehavior?) {
        mSymbolScaleBehavior = behavior
        changes.add(Property.SYMBOL_SCALE_BEHAVIOR)
    }

    @OptIn(MapboxExperimental::class)
    private fun applySymbolScaleBehavior() {
        if (!this::mMap.isInitialized) {
            return
        }
        mMap.symbolScaleBehavior = mSymbolScaleBehavior ?: SymbolScaleBehavior.fixed(1.0f)
    }

    fun setReactMaxPitch(maxPitch: Double?) {
        mMaxPitch = maxPitch
        changes.add(Property.MAX_PITCH)
    }

    private fun applyMaxPitch() {
        val maxPitch = mMaxPitch ?: DEFAULT_MAX_PITCH
        if (!this::mMap.isInitialized) {
            return
        }

        val currentBounds = mMap.getBounds()
        val builder = CameraBoundsOptions.Builder()
            .bounds(currentBounds.bounds)
            .maxZoom(currentBounds.maxZoom)
            .minZoom(currentBounds.minZoom)
            .minPitch(currentBounds.minPitch)
            .maxPitch(maxPitch)

        mMap.setBounds(builder.build())
    }

    fun setReactMinPitch(minPitch: Double?) {
        mMinPitch = minPitch
        changes.add(Property.MIN_PITCH)
    }

    private fun applyMinPitch() {
        val minPitch = mMinPitch ?: DEFAULT_MIN_PITCH
        if (!this::mMap.isInitialized) {
            return
        }

        val currentBounds = mMap.getBounds()
        val builder = CameraBoundsOptions.Builder()
            .bounds(currentBounds.bounds)
            .maxZoom(currentBounds.maxZoom)
            .minZoom(currentBounds.minZoom)
            .minPitch(minPitch)
            .maxPitch(currentBounds.maxPitch)

        mMap.setBounds(builder.build())
    }

    fun setReactStyleURL(styleURL: String) {
        mStyleURL = styleURL
        changes.add(Property.STYLE_URL)
    }
    fun applyStyleURL() {
        val styleURL = mStyleURL
        if (mMap != null && styleURL != null) {
            removeAllFeatureFromMap(RemovalReason.STYLE_CHANGE)
            if (isJSONValid(styleURL)) {
                styleLoaded = false
                mMap.loadStyleJson(styleURL, object : Style.OnStyleLoaded {
                    override fun onStyleLoaded(style: Style) {
                        styleLoaded(style)
                    }
                })
            } else {
                styleLoaded = false
                mMap.loadStyleUri(styleURL, object : Style.OnStyleLoaded {
                    override fun onStyleLoaded(style: Style) {
                        styleLoaded(style)
                    }
                },
                    object : OnMapLoadErrorListener {
                        override fun onMapLoadError(mapLoadingErrorEventData: MapLoadingErrorEventData) {
                            Logger.w("MapLoadError", mapLoadingErrorEventData.message)
                        }
                    }
                )
                addFeaturesToMap(false)
            }
        }
    }
    //endregion

    interface HandleTap {
        fun run(hitTouchableSources: List<RNMBXSource<*>?>?, hits: Map<String?, List<Feature?>?>)
    }

    fun handleTapInSources(
            sources: LinkedList<RNMBXSource<*>>, screenPoint: ScreenCoordinate,
            hits: HashMap<String?, List<Feature?>?>,
            hitTouchableSources: ArrayList<RNMBXSource<*>?>,
            handleTap: HandleTap
    ) {
        if (sources.isEmpty()) {
            handleTap.run(hitTouchableSources, hits)
            return
        }
        val source = sources.removeFirst()
        val hitbox = source.touchHitbox
        if (hitbox != null) {
            val density = getDisplayDensity()
            val halfWidth = hitbox["width"]!! / 2.0 * density
            val halfHeight = hitbox["height"]!! / 2.0 * density
            val screenBox = ScreenBox(
                    ScreenCoordinate(screenPoint.x - halfWidth,
                            screenPoint.y - halfHeight
                    ),
                    ScreenCoordinate(screenPoint.x + halfWidth,
                            screenPoint.y + halfHeight)
            )
            mMap.queryRenderedFeatures(RenderedQueryGeometry(screenBox),
                    RenderedQueryOptions(
                            source.layerIDs,
                            null
                    )
            ) { features ->
                if (features.isValue) {
                    features.value?.let { features ->
                        if (features.size > 0) {
                            val featuresList = ArrayList<Feature?>()
                            for (i in features) {
                                featuresList.add(i.feature)
                            }
                            hits[source.iD] = featuresList
                            hitTouchableSources.add(source)
                        }
                    }
                } else {
                    Logger.e("handleTapInSources", features.error ?: "n/a")
                }
                handleTapInSources(sources, screenPoint, hits, hitTouchableSources, handleTap)
            }
        }
    }

    // The SDK reports clicks only after the double-tap timeout (~300ms), even with double-tap zoom off.
    // With it off, report taps on finger-up instead, like iOS, and drop the SDK's late click.
    // While point annotations are on the map, keep the SDK path: they mark their own clicks through it.
    private val instantTaps: Boolean
        get() = !mapPlugins.gestures.doubleTapToZoomInEnabled && pointAnnotationCoordinators.all { it.annotations.isEmpty() }

    private val instantTapDetector by lazy {
        android.view.GestureDetector(mContext, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: android.view.MotionEvent): Boolean {
                if (!instantTaps || !::mMap.isInitialized) return false
                return handleMapClick(mMap.coordinateForPixel(ScreenCoordinate(e.x.toDouble(), e.y.toDouble())))
            }
        })
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        instantTapDetector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onMapClick(point: Point): Boolean = if (instantTaps) true else handleMapClick(point)

    private fun handleMapClick(point: Point): Boolean {
        val _this = this
        if (pointAnnotationCoordinators.any { it.getAndClearAnnotationClicked() }) {
            return true
        }
        if (deselectAnnotationOnTap) {
            var deselected = false
            for (coordinator in pointAnnotationCoordinators) {
                if (coordinator.deselectSelectedAnnotation()) {
                    deselected = true
                }
            }
            if (deselected) {
                return true
            }
        }
        val screenPointPx = mMap?.pixelForCoordinate(point)
        // A tap that reaches the map but lands within a MarkerView (e.g. on a non-interactive
        // part of it) should be absorbed by the marker, not fall through to touchable sources
        // (symbol/shape layers) or pins underneath it. See #4255 discussion.
        if (screenPointPx != null && isPointOnMarkerView(screenPointPx)) {
            return true
        }
        val touchableSources = allTouchableSources
        val hits = HashMap<String?, List<Feature?>?>()
        if (screenPointPx != null) {
            handleTapInSources(LinkedList(touchableSources), screenPointPx, hits, ArrayList(), object : HandleTap {
                override fun run(hitTouchableSources: List<RNMBXSource<*>?>?, hits: Map<String?, List<Feature?>?>) {
                    /** Android Mapbox SDK returns screen coordinates in physical pixels, while JS expects density-independent pixels. */
                    val screenPointDp = toDp(screenPointPx)
                    if (hits.size > 0) {
                        val source = getTouchableSourceWithHighestZIndex(hitTouchableSources as List<RNMBXSource<*>>?)
                        if (source != null && source.hasPressListener() && source.iD != null && source.iD in hits) {
                            source.onPress(RNMBXSource.OnPressEvent(
                                    hits[source.iD] as List<Feature>,
                                    GeoJSONUtils.toLatLng(point),
                                    screenPointDp
                            ))
                            return
                        }
                    }
                    val event = MapClickEvent(_this, LatLng(point), screenPointDp)
                    mManager.handleEvent(event)
                }

            })
        }
        return false
    }

    /**
     * Whether the given map-surface coordinate (physical pixels, from `pixelForCoordinate`) lands
     * within any `MarkerView` currently on the map. Converts to absolute screen coordinates so it
     * can be compared against each marker view's `getLocationOnScreen` bounds.
     */
    private fun isPointOnMarkerView(screenPointPx: ScreenCoordinate): Boolean {
        val markerViews = mFeatures.mapNotNull { it.feature as? RNMBXMarkerView }
        if (markerViews.isEmpty()) {
            return false
        }
        val mapLoc = IntArray(2)
        val mapView = mapView ?: return false
        mapView.getLocationOnScreen(mapLoc)
        val absX = mapLoc[0] + screenPointPx.x.toFloat()
        val absY = mapLoc[1] + screenPointPx.y.toFloat()
        return markerViews.any { it.containsScreenPoint(absX, absY) }
    }

    override fun onMapLongClick(point: Point): Boolean {
        val _this = this
        if (pointAnnotationCoordinators.any { it.getAndClearAnnotationDragged() }) {
            return true
        }
        val screenPointPx = mMap?.pixelForCoordinate(point)
        if (screenPointPx != null) {
            val screenPointDp = toDp(screenPointPx)
            val event = MapClickEvent(_this, LatLng(point), screenPointDp, EventTypes.MAP_LONG_CLICK)
            mManager.handleEvent(event)
        }

        return false
    }

    interface FoundLayerCallback {
        fun found(layer: Layer?)
    }

    private val layerWaiters: MutableMap<String, MutableList<FoundLayerCallback>> = HashMap()
    fun layerAdded(layer: Layer) {
        val layerId = layer.layerId
        val callbacks: List<FoundLayerCallback>? = layerWaiters[layerId]
        if (callbacks != null) {
            for (callback in callbacks) {
                callback.found(layer)
            }
        }
        layerWaiters.remove(layerId)
    }

    fun waitForLayer(layerID: String?, callback: FoundLayerCallback) {
        if(layerID == null){
            callback.found(null)
            return
        }
        if (savedStyle != null) {
            val layer = savedStyle?.getLayer(layerID)
            if (layer != null) {
                callback.found(layer)
                return
            }
        }
        var waiters = layerWaiters[layerID]
        if (waiters == null) {
            waiters = ArrayList()
            layerWaiters[layerID] = waiters
        }
        waiters.add(callback)
    }

    // region Events

    private fun sendCameraChangedEvents() {
        handleMapChangedEvent(EventTypes.REGION_IS_CHANGING)
        handleMapChangedEvent(EventTypes.CAMERA_CHANGED)
    }

    fun sendRegionDidChangeEvent() {
        handleMapChangedEvent(EventTypes.REGION_DID_CHANGE)
        mCameraChangeTracker.setReason(CameraChangeReason.NONE)
    }

    private fun handleMapChangedEvent(eventType: String) {
        this.wasGestureActive = isGestureActive
        if (!canHandleEvent(eventType)) return

        val event: IEvent
        event = when (eventType) {
            EventTypes.REGION_WILL_CHANGE, EventTypes.REGION_DID_CHANGE, EventTypes.REGION_IS_CHANGING -> MapChangeEvent(this, eventType, makeRegionPayload(null))
            EventTypes.CAMERA_CHANGED -> CameraChangeEvent(this, eventType, makeCameraPayload())
            EventTypes.MAP_IDLE -> MapChangeEvent(this, eventType, makeCameraPayload())
            else -> MapChangeEvent(this, eventType)
        }
        mManager.handleEvent(event)
    }

    fun setHandledMapChangedEvents(events: Array<String>) {
        // Camera changes before JS registers for them are never sent, so send the current camera when
        // it first does. A null set sends every event, the startup camera among them.
        val cameraChangedAdded = mHandledMapChangedEvents?.contains(EventTypes.CAMERA_CHANGED) == false
            && events.contains(EventTypes.CAMERA_CHANGED)
            && !events.contains(EventTypes.REGION_IS_CHANGING)
        mHandledMapChangedEvents = HashSet<String>(events.asList())
        if (cameraChangedAdded) {
            handleMapChangedEvent(EventTypes.CAMERA_CHANGED)
        }
    }

    private fun canHandleEvent(event: String): Boolean {
        val changedEvents = mHandledMapChangedEvents
        return changedEvents == null || changedEvents.contains(event)
    }

    private fun makeCameraPayload(): WritableMap {
        val position = mMap?.cameraState ?: return WritableNativeMap()
        val properties = WritableNativeMap()
        properties.putDouble("zoom", position.zoom)
        properties.putDouble("heading", position.bearing)
        properties.putDouble("pitch", position.pitch)
        properties.putArray("center", position.center.toReadableArray())
        try {
            val bounds = mMap.coordinateBoundsForCamera(position.toCameraOptions())

            val boundsMap = WritableNativeMap()
            boundsMap.putArray("ne", bounds.northeast.toReadableArray())
            boundsMap.putArray("sw", bounds.southwest.toReadableArray())

            properties.putMap("bounds", boundsMap)
        } catch (ex: Exception) {
            Logger.e(LOG_TAG, "An error occurred while attempting to make the region", ex)
        }
        val gestures = WritableNativeMap()
        gestures.putBoolean("isGestureActive", wasGestureActive/*mCameraChangeTracker.isUserInteraction*/)
        // gestures.putBoolean("isAnimatingFromGesture", if (null == isAnimated) mCameraChangeTracker.isAnimated else isAnimated)

        val state: WritableMap = WritableNativeMap()
        state.putMap("properties", properties)
        state.putMap("gestures", gestures)

        state.putDouble("timestamp", System.currentTimeMillis().toDouble())

        return state
    }

    private fun makeRegionPayload(isAnimated: Boolean?): WritableMap {
        val position = mMap?.cameraState ?: return WritableNativeMap()
        val latLng = LatLng(position.center.latitude(), position.center.longitude())
        val properties: WritableMap = WritableNativeMap()
        properties.putDouble("zoomLevel", position.zoom)
        properties.putDouble("heading", position.bearing)
        properties.putDouble("pitch", position.pitch)
        properties.putBoolean("animated",
                if (null == isAnimated) mCameraChangeTracker.isAnimated else isAnimated)
        properties.putBoolean("isUserInteraction", mCameraChangeTracker.isUserInteraction)
        try {
            val bounds = mMap.coordinateBoundsForCamera(position.toCameraOptions())
            properties.putArray("visibleBounds", bounds.toReadableArray())
        } catch (ex: Exception) {
            Logger.e(LOG_TAG, "An error occurred while attempting to make the region", ex)
        }
        return GeoJSONUtils.toPointFeature(latLng, properties)
    }

    // endregion

    /**
     * Adds the marker image to the map for use as a SymbolLayer icon
     */
    private fun setUpImage(loadedStyle: Style) {
        loadedStyle.addImage("MARKER_IMAGE_ID", BitmapFactory.decodeResource(
                this.resources, R.drawable.red_marker)
        )
    }

    val locationComponentManager: LocationComponentManager
        get() {
            if (mLocationComponentManager == null) {
                mLocationComponentManager = LocationComponentManager(this, mContext)
            }
            return mLocationComponentManager!!
        }

    fun getMapAsync(mapReady: OnMapReadyCallback) {
        mapReady.onMapReady(mMap)
    }

    //fun setTintColor(color: Int) {
    //    tintColor = color
    //    if (mLocationComponentManager != null) {
    //        mLocationComponentManager.tintColorChanged()
    //    }
    //}

    // region Methods

    fun getCenter(response: CommandResponse) {
        var center = mMap!!.cameraState!!.center

        response.success {
            val array: WritableArray = WritableNativeArray()
            array.pushDouble(center.longitude())
            array.pushDouble(center.latitude())
            it.putArray("center", array)
        }
    }

    fun getZoom(response: CommandResponse) {
        var zoom = mMap!!.cameraState!!.zoom

        response.success {
            it.putDouble("zoom", zoom)
        }
    }

    private fun getDisplayDensity(): Double {
        return mContext.resources.displayMetrics.density.toDouble()
    }

    /** Converts a point from physical pixels to density-independent pixels. */
    private fun toDp(pointPx: ScreenCoordinate): ScreenCoordinate {
        val density = getDisplayDensity()
        return ScreenCoordinate(pointPx.x / density, pointPx.y / density)
    }

    /** Converts a point from density-independent pixels to physical pixels. */
    private fun toPx(pointDp: ScreenCoordinate): ScreenCoordinate {
        val density = getDisplayDensity()
        return ScreenCoordinate(pointDp.x * density, pointDp.y * density)
    }

    /** Converts a bounding box from density-independent pixels to physical pixels. */
    private fun toPx(boxDp: ScreenBox): ScreenBox {
        val density = getDisplayDensity()
        return ScreenBox(
            ScreenCoordinate(boxDp.min.x * density, boxDp.min.y * density),
            ScreenCoordinate(boxDp.max.x * density, boxDp.max.y * density),
        )
    }

    fun getCoordinateFromView(pointDp: ScreenCoordinate, response: CommandResponse) {
        val pointPx = toPx(pointDp)

        val coordinate = mMap!!.coordinateForPixel(pointPx)

        response.success {
            it.putArray("coordinateFromView", coordinate.toReadableArray())
        }
    }

    fun getPointInView(coordinates: Point, response: CommandResponse) {
        val pointDp = toDp(mMap!!.pixelForCoordinate(coordinates))

        response.success {
            val array: WritableArray = WritableNativeArray()
            array.pushDouble(pointDp.x)
            array.pushDouble(pointDp.y)
            it.putArray("pointInView", array)
        }
    }

    fun queryRenderedFeaturesAtPoint(pointDp: ScreenCoordinate, filter: Expression?, layerIDs: List<String>?, response: CommandResponse) {
        if (mMap == null) {
            Logger.e("queryRenderedFeaturesAtPoint", "mapbox map is null")
            return
        }

        val pointPx = toPx(pointDp)
        val queryGeometry = RenderedQueryGeometry(pointPx)
        val layers = layerIDs?.takeUnless { it.isEmpty() } ?: null
        val queryOptions = RenderedQueryOptions(layers, filter)
        mMap.queryRenderedFeatures(queryGeometry, queryOptions) { features ->
            if (features.isValue) {
                val featuresList = ArrayList<Feature?>()
                for (i in features.value!!) {
                    featuresList.add(i.feature)
                }
                response.success {
                    it.putString("data", FeatureCollection.fromFeatures(featuresList).toJson())
                }
            } else {
                response.error(features.error ?: "n/a")
            }
        }
    }

    fun queryRenderedFeaturesInRect(rectDp: ScreenBox?, filter: Expression?, layerIDs: List<String>?, response: CommandResponse) {
        val size = mMap.getMapOptions().size

        val rectPx: ScreenBox =
            rectDp?.let { toPx(it) }
                ?: ScreenBox(
                    ScreenCoordinate(0.0, 0.0),
                    /** No conversion needed, screen size is already returned in physical pixels. */
                    ScreenCoordinate(size?.width?.toDouble() ?: 0.0, size?.height?.toDouble() ?: 0.0)
                )

        mMap.queryRenderedFeatures(
                RenderedQueryGeometry(rectPx),
                RenderedQueryOptions(layerIDs, filter)
        ) { features ->
            if (features.isValue) {
                val featuresList = ArrayList<Feature?>()
                for (i in features.value!!) {
                    featuresList.add(i.feature)
                }

                response.success {
                   it.putString("data", FeatureCollection.fromFeatures(featuresList).toJson())
                }
            } else {
                response.error(features.error ?: "n/a")
            }
        }
    }

    fun querySourceFeatures(sourceId: String, filter: Expression?, sourceLayerIDs: List<String>?, response: CommandResponse) {
        mMap.querySourceFeatures(
                sourceId,
                SourceQueryOptions(sourceLayerIDs, (filter ?: Value.nullValue()) as Value),
        ) { features ->
            if (features.isValue) {
                val featuresList = ArrayList<Feature?>()
                for (i in features.value!!) {
                    featuresList.add(i.feature)
                }

                response.success {
                    it.putString("data", FeatureCollection.fromFeatures(featuresList).toJson())
                }
            } else {
                response.error(features.error ?: "n/a")
            }
        }
    }

    fun getVisibleBounds(response: CommandResponse) {
        val bounds = mMap.coordinateBoundsForCamera(mMap.cameraState.toCameraOptions())

        response.success {
            it.putArray("visibleBounds", bounds.toReadableArray())
        }
    }

    fun takeSnap(writeToDisk: Boolean, response: CommandResponse) {
        val mapView = mapView ?: return response.error("takeSnap: the ${mapViewImpl} map has no MapView")
        mapView.snapshot { snapshot ->
            if (snapshot == null) {
                response.error("snapshot failed")
            } else {
                val uri: String? = if (writeToDisk) BitmapUtils.createTempFile(
                    mContext,
                    snapshot
                ) else BitmapUtils.createBase64(snapshot)

                response.success {
                    uri?.let { uri ->
                        it.putString("uri", uri)
                    }
                }
            }
        }
    }

    fun queryTerrainElevation(longitude: Double, latitude: Double, response: CommandResponse) {
        val result = mMap.getElevation(Point.fromLngLat(longitude, latitude))

        if (result != null) {
            response.success {
                it.putDouble("data", result)
            }
        } else {
            response.error("no elevation data")
        }
    }

    fun clearData(response: CommandResponse) {
        mMap.clearData { expected ->
            if (expected.isError()) {
                response.error(expected.error!!.toString())
            } else {
                response.success { it.putBoolean("data", true) }
            }
        }
    }

    fun setStyleLayerProperty(
      layerId: String,
      property: String,
      value: Value,
      response: CommandResponse
    ) {
        val expected = mMap.setStyleLayerProperty(layerId, property, value)
        if (expected.isError) {
            response.error(expected.error!!)
        } else {
            response.success { }
        }
    }

    fun setFeatureState(
      featureId: String,
      state: HashMap<String, Value>,
      sourceId: String,
      sourceLayerId: String?,
      response: CommandResponse
    ) {
        mMap.setFeatureStateCompat(
            sourceId,
            sourceLayerId,
            featureId,
            Value.valueOf(state)
        ) { expected ->
            if (expected.isError()) {
                response.error(expected.error!!.toString())
            } else {
                response.success { }
            }
        }
    }

    fun getFeatureState(
      featureId: String,
      sourceId: String,
      sourceLayerId: String?,
      response: CommandResponse
    ) {
        mMap.getFeatureState(sourceId, sourceLayerId, featureId) { expected ->
            if (expected.isValue) {
                response.success {
                    val state = expected.value?.contents;
                    if (state is Map<*,*>) {
                        it.putMap("featureState", writableMapOf(*state.toStringKeyPairs()))
                    } else {
                        it.putMap("featureState", Arguments.createMap())
                    }
                }
            } else {
                response.error(expected.error ?: "Unknown error")
            }
        }
    }

    fun removeFeatureState(
      featureId: String,
      stateKey: String?,
      sourceId: String,
      sourceLayerId: String?,
      response: CommandResponse
    ) {
        mMap.removeFeatureStateCompat(
            sourceId,
            sourceLayerId,
            featureId,
            stateKey
        ) { expected ->
            if (expected.isError()) {
                response.error(expected.error?.toString() ?: "Unknown error")
            } else {
                response.success { }
            }
        }
    }

    fun match(layer: Layer, sourceId:String, sourceLayerId: String?) : Boolean {
        fun match(actSourceId: String, actSourceLayerId: String?) : Boolean {
            return (actSourceId == sourceId && ((sourceLayerId == null) || (sourceLayerId == actSourceLayerId)))
        }
        return when (layer) {
            is BackgroundLayer -> false
            is LocationIndicatorLayer -> false
            is SkyLayer -> false
            is CircleLayer -> match(layer.sourceId, layer.sourceLayer)
            is FillExtrusionLayer -> match(layer.sourceId, layer.sourceLayer)
            is FillLayer -> match(layer.sourceId, layer.sourceLayer)
            is HeatmapLayer -> match(layer.sourceId, layer.sourceLayer)
            is HillshadeLayer -> match(layer.sourceId, layer.sourceLayer)
            is LineLayer -> match(layer.sourceId, layer.sourceLayer)
            is RasterLayer -> match(layer.sourceId, layer.sourceLayer)
            is SymbolLayer -> match(layer.sourceId, layer.sourceLayer)
            else -> {
                logE("MapView", "Layer type: $layer.type unknown.")
                false
            }
        }
    }

    fun setSourceVisibility(
        visible: Boolean,
        sourceId: String,
        sourceLayerId: String?
    ) {
        if (mMap == null) {
            Logger.e("MapView", "setSourceVisibility, map is null")
            return
        }
        val style = mMap.getStyle();

        val styleLayers = style?.styleLayers
        if (styleLayers == null) {
            Logger.e("MapView", "setSourceVisibility, map.getStyle().styleLayers is null")
            return
        }

        styleLayers.forEach {
            val layer = style.getLayer(it.id)
            if ((layer != null) && match(layer, sourceId, sourceLayerId)) {
                layer.visibility(
                    if (visible) Visibility.VISIBLE else Visibility.NONE
                )
            }
        }
    }
    // endregion

    companion object {
        const val LOG_TAG = "RNMBXMapView"

        // Mapbox SDK defaults, restored when the prop is removed.
        private const val DEFAULT_MIN_PITCH = 0.0
        private const val DEFAULT_MAX_PITCH = 85.0

        private val debugOptionsByName = mapOf(
            "tileBorders" to MapViewDebugOptions.TILE_BORDERS,
            "parseStatus" to MapViewDebugOptions.PARSE_STATUS,
            "timestamps" to MapViewDebugOptions.TIMESTAMPS,
            "collision" to MapViewDebugOptions.COLLISION,
            "overdraw" to MapViewDebugOptions.OVERDRAW,
            "stencilClip" to MapViewDebugOptions.STENCIL_CLIP,
            "depthBuffer" to MapViewDebugOptions.DEPTH_BUFFER,
            "modelBounds" to MapViewDebugOptions.MODEL_BOUNDS,
            "light" to MapViewDebugOptions.LIGHT,
            "camera" to MapViewDebugOptions.CAMERA,
            "padding" to MapViewDebugOptions.PADDING,
            "terrainWireframe" to MapViewDebugOptions.TERRAIN_WIREFRAME,
            "layers2DWireframe" to MapViewDebugOptions.LAYERS2_DWIREFRAME,
            "layers3DWireframe" to MapViewDebugOptions.LAYERS3_DWIREFRAME,
        )
    }

    private fun createMap() {
        val impl = mapViewImpl
        val externalMapFactory = impl?.let { RNMBXMapViewFactory.getExternalMap(it) }
        if (impl != null && externalMapFactory != null) {
            val external = externalMapFactory(impl, this)
            if (external == null) {
                Logger.w(LOG_TAG, "The ${impl} factory has no map for this MapView, it stays empty")
                mapUnavailable = true
                mapReleased = true
                return
            }
            mExternalMap = external
            external.attach(this)
            mMap = external.mapboxMap
            setUpMap(mMap)
            return
        }
        createMapView()
    }

    fun createAndAddMapView(mapViewImpl: String): MapView? {
        RNMBXMapViewFactory.get(mapViewImpl)?.let {
            return it(mapViewImpl, this);
        }
        return null;
    }

    fun createMapView() : MapView {
        var created = false;
        mapViewImpl?.also {impl ->
            createAndAddMapView(impl)?.let { mapView ->
                mMapView = mapView
                created = true;
            }
        }
        if (!created) {
            var options: MapInitOptions? = null
            if (transparent && surfaceView == true) {
                Logger.w(LOG_TAG, "surfaceView is ignored with transparent, a SurfaceView cannot be transparent so TextureView is used")
            }
            if (surfaceView == false || transparent) {
                options = MapInitOptions(context = mContext, textureView = true)
            }
            val mapView = if (options != null) MapView(mContext, options) else MapView(mContext)
            mMapView = mapView


            val matchParent = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            mapView.setLayoutParams(matchParent)
            addView(mapView)
        }
        this.addOnLayoutChangeListener(this)

        val map = mMapView.getMapboxMap()
        mMap = map
        setUpMap(map)
        return mMapView
    }

    private fun setUpMap(map: MapboxMap) {
        val _this = this

        onMapReady(map)

        map.addOnMapLoadedListener(OnMapLoadedListener { (begin, end) -> _this.handleMapChangedEvent(EventTypes.DID_FINISH_LOADING_MAP) })
        map.addOnStyleLoadedListener(OnStyleLoadedListener { (begin, end) -> _this.handleMapChangedEvent(EventTypes.DID_FINISH_LOADING_STYLE) })
        map.addOnStyleImageMissingListener(OnStyleImageMissingListener { (begin, end, id) ->
            for (images in mImages) {
                if (images.addMissingImageToStyle(id, map)) {
                    return@OnStyleImageMissingListener
                }
            }
            for (images in mImages) {
                images.sendImageMissingEvent(id, map)
            }
        })

        mapView?.let { RNMBXMarkerViewManager.markerViewContainerSizeFixer(this, it.viewAnnotationManager) }

        this.setupEvents(map)
        languageRejectionSubscription = map.subscribeMapLoadingError { warnIfLanguageRejected(it) }
    }

    init {
        offscreenAnnotationViewContainer = FrameLayout(getContext())
        val p = FrameLayout.LayoutParams(0, 0)
        p.setMargins(-10000, -10000, -10000, -10000)
        offscreenAnnotationViewContainer?.setLayoutParams(p)
        addView(offscreenAnnotationViewContainer)

        mSources = HashMap()
        mImages = ArrayList()
    }

    // region Ornaments

    private fun toGravity(kind: String, viewPosition: Int): Int {
        return when (viewPosition) {
            0 -> (Gravity.TOP or Gravity.START)
            1 -> (Gravity.TOP or Gravity.END)
            2 -> (Gravity.BOTTOM or Gravity.START)
            3 -> (Gravity.BOTTOM or Gravity.END)
            else -> {
                Logger.e(
                    "MapView",
                    "Unexpected viewPosition for $kind: $viewPosition should be between 0 and 3"
                )
                0
            }
        }
    }

    private fun updateOrnament(kind: String, from: OrnamentSettings, to: GenericOrnamentSettings) {
        from.enabled?.let { to.enabled = it }
        if (from.position >= 0) {
            to.position = toGravity(kind, from.position)
        }

        from.margins?.let {
            val pixelDensity = resources.displayMetrics.density
            val x: Int? = it.getDouble("x")?.let { (it * pixelDensity).toInt() }
            val y: Int? = it.getDouble("y")?.let { (it * pixelDensity).toInt() }

            val horizontalGravity = to.position and Gravity.HORIZONTAL_GRAVITY_MASK
            val verticalGravity = to.position and Gravity.VERTICAL_GRAVITY_MASK

            when (horizontalGravity) {
                Gravity.LEFT -> { to.setHMargins(x?.toFloat(), 0f)  }
                Gravity.RIGHT -> { to.setHMargins(0f, x?.toFloat())  }
                Gravity.CENTER_HORIZONTAL ->{ to.setHMargins(x?.toFloat(), x?.toFloat())  }
                else -> Logger.e(
                    "MapView",
                    "${kind}ViewMargins: unexpected absolute pos: $horizontalGravity"
                )
            }
            when (verticalGravity) {
                Gravity.TOP -> { to.setVMargins(y?.toFloat(), 0f)  }
                Gravity.BOTTOM -> { to.setVMargins(0f, y?.toFloat())  }
                Gravity.CENTER_VERTICAL -> { to.setVMargins(y?.toFloat(), y?.toFloat())  }
                else -> Logger.e(
                    "MapView",
                    "${kind}ViewMargins: unexpected vertical pos: $verticalGravity"
                )
            }
        }
    }

    var mCompassSettings = OrnamentSettings(enabled = false)
    var mCompassFadeWhenNorth = false

    fun setReactCompassEnabled(compassEnabled: Boolean) {
        mCompassSettings.enabled = compassEnabled
        changes.add(Property.COMPASS)
    }

    fun setReactCompassFadeWhenNorth(compassFadeWhenNorth: Boolean) {
        mCompassFadeWhenNorth = compassFadeWhenNorth
        changes.add(Property.COMPASS)
    }

    fun setReactCompassViewMargins(compassViewMargins: ReadableMap?) {
        mCompassSettings.margins = compassViewMargins
        changes.add(Property.COMPASS)
    }

    fun setReactCompassViewPosition(compassViewPosition: Int) {
        mCompassSettings.position = compassViewPosition
        changes.add(Property.COMPASS)
    }

    fun setReactCompassPosition(compassPosition: ReadableMap?) {
        mCompassSettings.setPosAndMargins(compassPosition)
        changes.add(Property.COMPASS)
    }

    var mCompassImage: String? = null
    private var mCompassImageSubscription: Subscription? = null

    fun setReactCompassImage(compassImage: String?) {
        mCompassImage = compassImage?.ifEmpty { null }
        changes.add(Property.COMPASS)
    }

    private fun applyCompass() {
        mapView?.compass?.updateSettings {
            fadeWhenFacingNorth = mCompassFadeWhenNorth
            updateOrnament("compass", mCompassSettings, this.toGenericOrnamentSettings())
        }
        applyCompassImage()
        workaroundToRelayoutChildOfMapView()
    }

    private fun applyCompassImage() {
        mCompassImageSubscription?.cancel()
        // Images from <Images> can be added (or finish downloading) later, and again on style reload.
        mCompassImageSubscription = mCompassImage?.let { name ->
            imageManager.subscribe(name) { _, image -> setCompassImage(image) }
        }
        setCompassImage(mCompassImage?.let { savedStyle?.getStyleImage(it) })
    }

    private fun setCompassImage(image: Image?) {
        mapView?.compass?.updateSettings {
            this.image = image?.toImageHolder() ?: ImageHolder.from(CR.drawable.mapbox_compass_icon)
        }
    }

    var mScaleBarSettings = OrnamentSettings(enabled = false)
    var mScaleBarUnits: String? = null

    fun setReactScaleBarEnabled(scaleBarEnabled: Boolean) {
        mScaleBarSettings.enabled = scaleBarEnabled
        changes.add(Property.SCALEBAR)
    }

    fun setReactScaleBarViewMargins(scaleBarMargins: ReadableMap) {
        mScaleBarSettings.margins = scaleBarMargins
        changes.add(Property.SCALEBAR)
    }

    fun setReactScaleBarViewPosition(scaleBarPosition: Int) {
        mScaleBarSettings.position = scaleBarPosition
        changes.add(Property.SCALEBAR)
    }

    fun setReactScaleBarPosition(scaleBarPosition: ReadableMap?) {
        mScaleBarSettings.setPosAndMargins(scaleBarPosition)
        changes.add(Property.SCALEBAR)
    }

    fun setReactScaleBarUnits(units: String?) {
        mScaleBarUnits = units
        changes.add(Property.SCALEBAR)
    }

    private fun applyScaleBar() {
        mapView?.scalebar?.updateSettings {
            updateOrnament("scaleBar", mScaleBarSettings, this.toGenericOrnamentSettings())
            mScaleBarUnits?.let { units ->
                distanceUnits = when (units) {
                    "imperial" -> com.mapbox.maps.plugin.DistanceUnits.IMPERIAL
                    "nautical" -> com.mapbox.maps.plugin.DistanceUnits.NAUTICAL
                    else -> com.mapbox.maps.plugin.DistanceUnits.METRIC
                }
            }
        }
        workaroundToRelayoutChildOfMapView()
    }

    fun workaroundToRelayoutChildOfMapView() {
        val mapView = mapView ?: return
        if (mapView.width == 0 && mapView.height == 0) {
            return
        }

        mapView.requestLayout();
        mapView.forceLayout();

        mapView.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        );
        mapView.layout(mapView.left, mapView.top, mapView.right, mapView.bottom)
    }

    // endregion

    private fun getGravityAndMargin (position:ReadableMap): Pair<Int, IntArray> {
        var gravity = Gravity.NO_GRAVITY
        if (position.hasKey("left")) {
            gravity = gravity or Gravity.START
        }
        if (position.hasKey("right")) {
            gravity = gravity or Gravity.END
        }
        if (position.hasKey("top")) {
            gravity = gravity or Gravity.TOP
        }
        if (position.hasKey("bottom")) {
            gravity = gravity or Gravity.BOTTOM
        }
        val density = getDisplayDensity()
        val margin = intArrayOf(
            if (position.hasKey("left")) density.toInt() * position.getInt("left") else 0,
            if (position.hasKey("top")) density.toInt() * position.getInt("top") else 0,
            if (position.hasKey("right")) density.toInt() * position.getInt("right") else 0,
            if (position.hasKey("bottom")) density.toInt() * position.getInt("bottom") else 0,
        )
        return Pair(gravity, margin)
    }

    // region Attribution
    var mAttributionSettings = OrnamentSettings(enabled = getAttributionSettings().enabled)

    fun setReactAttributionEnabled(attributionEnabled: Boolean?) {
        mAttributionSettings.enabled = attributionEnabled
        changes.add(Property.ATTRIBUTION)
    }

    fun setReactAttributionViewMargins(margins: ReadableMap) {
        mAttributionSettings.margins = margins
        changes.add(Property.ATTRIBUTION)
    }

    fun setReactAttributionViewPosition(position: Int) {
        mAttributionSettings.position = position
        changes.add(Property.ATTRIBUTION)
    }

    fun setReactAttributionPosition(position: ReadableMap?) {
        mAttributionSettings.setPosAndMargins(position)
        changes.add(Property.ATTRIBUTION)
    }

    private fun applyAttribution() {
        mapView?.attribution?.updateSettings {
            updateOrnament("attribution", mAttributionSettings, this.toGenericOrnamentSettings())
        }
        workaroundToRelayoutChildOfMapView()
    }
    //endregion

    // region Logo
    private var mLogoEnabled: Boolean? = null;
    private var mLogoGravity: Int? = null
    private var mLogoMargin: IntArray? = null

    var mLogoSettings = OrnamentSettings(enabled = null)

    fun setReactLogoEnabled(enabled: Boolean?) {
        mLogoSettings.enabled = enabled
        changes.add(Property.LOGO)
    }

    fun setReactLogoMargins(margins: ReadableMap) {
        mLogoSettings.margins = margins
        changes.add(Property.LOGO)
    }

    fun setReactLogoViewPosition(position: Int) {
        mLogoSettings.position = position
        changes.add(Property.LOGO)
    }

    fun setReactLogoPosition(position: ReadableMap?) {
        mLogoSettings.setPosAndMargins(position)
        changes.add(Property.LOGO)
    }

    private fun applyLogo() {
        mapView?.logo?.updateSettings {
            updateOrnament("logo", mLogoSettings, this.toGenericOrnamentSettings())
        }
        workaroundToRelayoutChildOfMapView()
    }
    // endregion

    // region lifecycle
    private val lifecycle : RNMBXLifeCycle by lazy { RNMBXLifeCycle() }

    fun getLifecycleState() : Lifecycle.State {
        return this.lifecycle.getState()
    }

    override fun onDetachedFromWindow() {
        mLocationComponentManager?.onDetachedFromWindow()
        lifecycle.onDetachedFromWindow()
        super.onDetachedFromWindow();
    }

    /* FMTODO
    override fun onDestroy() {
        this.removeOnLayoutChangeListener(this)
        removeAllFeaturesFromMap(RemovalReason.ON_DESTROY)
        mapView.viewAnnotationManager.removeAllViewAnnotations()
        mLocationComponentManager?.onDestroy();

        lifecycle.onDestroy()
        super.onDestroy()
    }
     */

    fun onDropViewInstance() {
        mExternalMap?.detach(this)
        releaseMap()
        lifecycle.onDestroy()
    }

    internal fun releaseMap() {
        if (mapReleased) return
        mapReleased = true
        languageRejectionSubscription?.cancel()
        languageRejectionSubscription = null
        mapLoadingErrorSubscription?.cancel()
        mapLoadingErrorSubscription = null
        removeAllFeaturesFromMap(RemovalReason.ON_DESTROY)
        mapView?.viewAnnotationManager?.removeAllViewAnnotations()
        mLocationComponentManager?.onDestroy()
    }

    override fun onAttachedToWindow() {
        lifecycle.onAttachedToWindow(this)
        super.onAttachedToWindow()
        Handler(Looper.getMainLooper()).post {
            lifecycle.afterAttachFromLooper()
            // Camera.addToMap applies defaultSettings in the attach callbacks (#4213).
            startupCameraEvents.markReady()
        }
    }

    fun callIfAttachedToWindow(callback: () -> Unit) {
       lifecycle.callIfAttachedToWindow(callback)
    }

    // The SurfaceView adds the map to the window's transparent-region hint, which is only recomputed on layout, so on
    // translucent (edge-to-edge) windows SurfaceFlinger skips view annotations moved by translation; keep the map out.
    override fun gatherTransparentRegion(region: Region?): Boolean {
        val opaque = super.gatherTransparentRegion(region)
        if (region != null) {
            val location = IntArray(2)
            getLocationInWindow(location)
            region.op(location[0], location[1], location[0] + width, location[1] + height, Region.Op.DIFFERENCE)
        }
        return opaque
    }

    override fun onLayoutChange(
        v: View?,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        oldLeft: Int,
        oldTop: Int,
        oldRight: Int,
        oldBottom: Int
    ) {
        val mapView = mapView?.takeIf { ownsMap } ?: return
        mapView.post {
            mapView.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
            )
            mapView.layout(mapView.left, mapView.top, mapView.right, mapView.bottom)
        }
    }


    // endregion
}

// region requestDisallowInterceptTouchEvent
fun RNMBXMapView.updateRequestDisallowInterceptTouchEvent(oldValue: Boolean, value: Boolean) {
    if (oldValue == value) {
        return
    }
    if (value) {
        withMapView {
            it.setOnTouchListener { view, event ->
                this.requestDisallowInterceptTouchEvent(true)
                view.onTouchEvent(event)
                true
            }
        }
    } else {
        withMapView {
            it.setOnTouchListener { view, event ->
                view.onTouchEvent(event)
            }
        }
    }
}
// endregion


fun OrnamentSettings.setPosAndMargins(posAndMargins: ReadableMap?) {
    if (posAndMargins == null) { return }

    val bottom_mask = 2;
    val right_mask = 1;

    var margins = WritableNativeMap()
    var position = 0;
    if (posAndMargins
            .hasKey("bottom")) {
        margins.putInt("y", posAndMargins.getInt("bottom"))
        position = position or bottom_mask
    } else {
        if (posAndMargins.hasKey("top")) {
            margins.putInt("y", posAndMargins.getInt("top"))
        }
    }

    if (posAndMargins.hasKey("left")) {
        margins.putInt("x", posAndMargins.getInt("left"))
    } else {
        if (posAndMargins.hasKey("right")) {
            position = position or right_mask
            margins.putInt("x", posAndMargins.getInt("right"))
        }
    }
    this.position = position
    this.margins = margins
}



