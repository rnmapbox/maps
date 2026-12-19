package com.rnmapbox.rnmbx.modules

import android.os.Handler
import androidx.annotation.Nullable
import com.facebook.react.bridge.Promise
import com.mapbox.maps.extension.style.layers.properties.generated.LineJoin
import com.facebook.react.module.annotations.ReactModule
import com.rnmapbox.rnmbx.modules.RNMBXModule
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.rnmapbox.rnmbx.events.constants.EventTypes
import com.rnmapbox.rnmbx.modules.RNMBXOfflineModule
import com.rnmapbox.rnmbx.modules.RNMBXLocationModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.bridge.Dynamic
import com.facebook.react.bridge.ReadableType
import com.mapbox.bindgen.Value
import com.facebook.react.common.MapBuilder
import com.mapbox.bindgen.None
import com.mapbox.common.*
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.Style
import com.rnmapbox.rnmbx.components.camera.constants.CameraMode
import com.rnmapbox.rnmbx.utils.Logger
import java.util.HashMap

import com.rnmapbox.rnmbx.v11compat.resourceoption.*
import com.rnmapbox.rnmbx.v11compat.mapboxmap.*
import java.util.regex.PatternSyntaxException

@ReactModule(name = RNMBXModule.REACT_CLASS)
class RNMBXModule(private val mReactContext: ReactApplicationContext) : ReactContextBaseJavaModule(
    mReactContext
) {
    private val mUiThreadHandler: Handler? = null
    override fun getName(): String {
        return REACT_CLASS
    }

    override fun getConstants(): Map<String, Any>? {
        // map style urls
        val styleURLS: MutableMap<String, String> = HashMap()
        styleURLS["Street"] = Style.MAPBOX_STREETS
        styleURLS["Dark"] = Style.DARK
        styleURLS["Light"] = Style.LIGHT
        styleURLS["Outdoors"] = Style.OUTDOORS
        styleURLS["Satellite"] = Style.SATELLITE
        styleURLS["SatelliteStreet"] = Style.SATELLITE_STREETS
        styleURLS["TrafficDay"] = Style.TRAFFIC_DAY
        styleURLS["TrafficNight"] = Style.TRAFFIC_NIGHT

        // tile server
        val tileServers: MutableMap<String, String> = HashMap()
        tileServers["Mapbox"] = "mapbox"

        // impl
        val impl: MutableMap<String, String> = HashMap()
        impl["Library"] = "mapbox"

        // events
        val eventTypes: MutableMap<String, String> = HashMap()
        eventTypes["MapClick"] = EventTypes.MAP_CLICK
        eventTypes["MapLongClick"] = EventTypes.MAP_LONG_CLICK
        eventTypes["RegionWillChange"] = EventTypes.REGION_WILL_CHANGE
        eventTypes["RegionIsChanging"] = EventTypes.REGION_IS_CHANGING // deprecated
        eventTypes["CameraChanged"] = EventTypes.CAMERA_CHANGED
        eventTypes["RegionDidChange"] = EventTypes.REGION_DID_CHANGE // deprecated
        eventTypes["MapIdle"] = EventTypes.MAP_IDLE
        eventTypes["UserLocationUpdated"] = EventTypes.USER_LOCATION_UPDATED
        eventTypes["WillStartLoadingMap"] = EventTypes.WILL_START_LOADING_MAP
        eventTypes["DidFinishLoadingMap"] = EventTypes.DID_FINISH_LOADING_MAP
        eventTypes["DidFailLoadingMap"] = EventTypes.DID_FAIL_LOADING_MAP
        eventTypes["WillStartRenderingFrame"] = EventTypes.WILL_START_RENDERING_FRAME
        eventTypes["DidFinishRenderingFrame"] = EventTypes.DID_FINISH_RENDERING_FRAME
        eventTypes["DidFinishRenderingFrameFully"] = EventTypes.DID_FINISH_RENDERING_FRAME_FULLY
        eventTypes["WillStartRenderingMap"] = EventTypes.WILL_START_RENDERING_MAP
        eventTypes["DidFinishRenderingMap"] = EventTypes.DID_FINISH_RENDERING_MAP
        eventTypes["DidFinishRenderingMapFully"] = EventTypes.DID_FINISH_RENDERING_MAP_FULLY
        eventTypes["DidFinishLoadingStyle"] = EventTypes.DID_FINISH_LOADING_STYLE
        eventTypes["MapLoadingError"] = EventTypes.MAP_LOADING_ERROR

        // style source constants
        val styleSourceConsts: MutableMap<String, String> = HashMap()
        styleSourceConsts["DefaultSourceID"] = "composite"

        // line layer constants
        val lineJoin: MutableMap<String, String> = HashMap()
        lineJoin["Bevel"] = LineJoin.BEVEL.value
        lineJoin["Round"] = LineJoin.ROUND.value
        lineJoin["Miter"] = LineJoin.MITER.value

        // camera modes
        val cameraModes: MutableMap<String, Int> = HashMap()
        cameraModes["Flight"] = CameraMode.FLIGHT
        cameraModes["Ease"] = CameraMode.EASE
        cameraModes["Linear"] = CameraMode.LINEAR
        cameraModes["Move"] = CameraMode.MOVE
        cameraModes["None"] = CameraMode.NONE

        // offline region download states
        val offlinePackDownloadStates: MutableMap<String, String> = HashMap()
        offlinePackDownloadStates["Inactive"] = TileRegionPackState.INACTIVE.rawValue
        offlinePackDownloadStates["Active"] = TileRegionPackState.ACTIVE.rawValue
        offlinePackDownloadStates["Complete"] = TileRegionPackState.COMPLETE.rawValue
        offlinePackDownloadStates["Unknown"] = TileRegionPackState.UNKNOWN.rawValue

        // offline module callback names
        val offlineModuleCallbackNames: MutableMap<String, String> = HashMap()
        offlineModuleCallbackNames["Error"] = RNMBXOfflineModule.OFFLINE_ERROR
        offlineModuleCallbackNames["Progress"] = RNMBXOfflineModule.OFFLINE_PROGRESS

        // location module callback names
        val locationModuleCallbackNames: MutableMap<String, String> = HashMap()
        locationModuleCallbackNames["Update"] = RNMBXLocationModule.LOCATION_UPDATE
        return MapBuilder.builder<String, Any>()
            // Deprecated: means v10 or later, always true. Will be removed in next major version.
            .put("MapboxV10", true)
            .put("StyleURL", styleURLS)
            .put("EventTypes", eventTypes)
            .put("StyleSource", styleSourceConsts)
            .put("CameraModes", cameraModes)
            .put("LineJoin", lineJoin)
            .put("OfflinePackDownloadState", offlinePackDownloadStates)
            .put("OfflineCallbackName", offlineModuleCallbackNames)
            .put("LocationCallbackName", locationModuleCallbackNames)
            .put("TileServers", tileServers)
            .put("Implementation", impl)
            .build()
    }

    @ReactMethod
    fun setTelemetryEnabled(telemetryEnabled: Boolean) {
        TelemetryUtils.setEventsCollectionState(telemetryEnabled) { response ->
            if (response.isError) {
                Logger.e(LOG_TAG, "setTelemetryEnabled failed: ${response.error}")
            }
        }
    }

    @ReactMethod
    fun clearData(promise: Promise) {
        mReactContext.runOnUiQueueThread {
            MapboxMap.clearData(mReactContext) {
                if (it.isValue) {
                    if (it.value == None.getInstance()) {
                        promise.resolve(null)
                    } else {
                        promise.resolve(it.value)
                    }
                } else {
                    promise.reject("error", "RNMBXModule.clearError ${it.error}")
                }
            }
        }
    }

    /** Sets [MapboxCommonSettings.LANGUAGE] in the persistent settings storage, see https://docs.mapbox.com/help/dive-deeper/maps-internationalization/ */
    @ReactMethod
    fun setLanguage(language: Dynamic, promise: Promise) {
        val settings = SettingsServiceFactory.getInstance(SettingsServiceStorageType.PERSISTENT)
        val result = when (language.type) {
            ReadableType.Null -> settings.erase(MapboxCommonSettings.LANGUAGE)
            ReadableType.String -> settings.set(MapboxCommonSettings.LANGUAGE, Value(language.asString()!!))
            ReadableType.Array -> {
                val tags = language.asArray()!!
                settings.set(MapboxCommonSettings.LANGUAGE, Value((0 until tags.size()).mapNotNull { tags.getString(it) }.map { Value(it) }))
            }
            else -> {
                promise.reject("error", "setLanguage: language must be a string, an array of strings or null, got ${language.type}")
                return
            }
        }
        if (result.isValue) {
            promise.resolve(null)
        } else {
            promise.reject("error", "setLanguage: ${result.error}")
        }
    }

    /** Sets [MapboxCommonSettings.WORLDVIEW] in the persistent settings storage, see https://docs.mapbox.com/help/dive-deeper/maps-internationalization/ */
    @ReactMethod
    fun setWorldview(worldview: Dynamic, promise: Promise) {
        val settings = SettingsServiceFactory.getInstance(SettingsServiceStorageType.PERSISTENT)
        val result = when (worldview.type) {
            ReadableType.Null -> settings.erase(MapboxCommonSettings.WORLDVIEW)
            ReadableType.String -> settings.set(MapboxCommonSettings.WORLDVIEW, Value(worldview.asString()!!))
            else -> {
                promise.reject("error", "setWorldview: worldview must be a string or null, got ${worldview.type}")
                return
            }
        }
        if (result.isValue) {
            promise.resolve(null)
        } else {
            promise.reject("error", "setWorldview: ${result.error}")
        }
    }

    @ReactMethod
    fun setAccessToken(accessToken: String?, promise: Promise) {
        mReactContext.runOnUiQueueThread(Runnable {
            setMapboxAccessToken(reactApplicationContext, accessToken)
            promise.resolve(accessToken)
        })
    }

    @ReactMethod
    fun setWellKnownTileServer(tileServer: String?) {
        Logger.e(LOG_TAG, "setWellKnownTileServer is deprecated and will be removed")
    }

    @ReactMethod
    fun addCustomHeader(headerName: String, headerValue: String) {
        addCustomHeaderWithOptions(headerName, headerValue)
    }

    @ReactMethod
    fun addCustomHeaderWithOptions(headerName: String, headerValue: String, options: ReadableMap? = Arguments.createMap()) {
        try {
            val urlRegexp = options?.getString("urlRegexp")?.toRegex()
            CustomHttpHeaders.addCustomHeader(headerName, headerValue, CustomHttpHeadersOptions(urlRegexp = urlRegexp))
        } catch (e: PatternSyntaxException) {
            Logger.e(CustomHttpHeaders.LOG_TAG, e.localizedMessage ?: "Error converting ${options?.getString("urlRegexp")} to regex")
        }
    }

    @ReactMethod
    fun removeCustomHeader(headerName: String) {
        CustomHttpHeaders.removeCustomHeader(headerName)
    }

    companion object {
        const val REACT_CLASS = "RNMBXModule"
        const val LOG_TAG = "RNMBXModule"
        private val customHeaderInterceptorAdded = false
        @JvmStatic
        fun getAccessToken(reactContext: ReactApplicationContext?): String {
            return getMapboxAccessToken(reactContext)
        }
    }
}
