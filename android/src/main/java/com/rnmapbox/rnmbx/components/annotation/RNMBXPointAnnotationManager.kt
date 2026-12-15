package com.rnmapbox.rnmbx.components.annotation

import com.facebook.react.bridge.Dynamic
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.common.MapBuilder
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.ViewManagerDelegate
import com.facebook.react.uimanager.annotations.ReactProp
import com.facebook.react.viewmanagers.RNMBXPointAnnotationManagerDelegate
import com.facebook.react.viewmanagers.RNMBXPointAnnotationManagerInterface
import com.rnmapbox.rnmbx.components.AbstractEventEmitter
import com.rnmapbox.rnmbx.components.styles.sources.RNMBXShapeSource
import com.rnmapbox.rnmbx.events.constants.EventKeys
import com.rnmapbox.rnmbx.events.constants.eventMapOf
import com.rnmapbox.rnmbx.utils.GeoJSONUtils.toPointGeometry
import com.rnmapbox.rnmbx.utils.ViewTagResolver
import com.rnmapbox.rnmbx.utils.Logger

class RNMBXPointAnnotationManager(reactApplicationContext: ReactApplicationContext, val viewTagResolver: ViewTagResolver) : AbstractEventEmitter<RNMBXPointAnnotation>(reactApplicationContext),
  RNMBXPointAnnotationManagerInterface<RNMBXPointAnnotation> {

    private val mDelegate: ViewManagerDelegate<RNMBXPointAnnotation>

    init {
        mDelegate = RNMBXPointAnnotationManagerDelegate(this)
    }

    override fun getDelegate(): ViewManagerDelegate<RNMBXPointAnnotation> {
        return mDelegate
    }

    override fun getName(): String {
        return REACT_CLASS
    }

    override fun customEvents(): Map<String, String> {
        return eventMapOf(
            EventKeys.POINT_ANNOTATION_SELECTED to "onMapboxPointAnnotationSelected",
            EventKeys.POINT_ANNOTATION_DESELECTED to "onMapboxPointAnnotationDeselected",
            EventKeys.POINT_ANNOTATION_DRAG_START to "onMapboxPointAnnotationDragStart",
            EventKeys.POINT_ANNOTATION_DRAG to "onMapboxPointAnnotationDrag",
            EventKeys.POINT_ANNOTATION_DRAG_END to "onMapboxPointAnnotationDragEnd"
        )
    }

    override fun createViewInstance(reactContext: ThemedReactContext): RNMBXPointAnnotation {
        return RNMBXPointAnnotation(reactContext, this)
    }

    override fun onDropViewInstance(view: RNMBXPointAnnotation) {
        val reactTag = view.id

        viewTagResolver.viewRemoved(reactTag)
        super.onDropViewInstance(view)
    }

    fun tagAssigned(reactTag: Int) {
        return viewTagResolver.tagAssigned(reactTag)
    }

    @ReactProp(name = "id")
    override fun setId(annotation: RNMBXPointAnnotation, id: Dynamic) {
        annotation.iD = id.asString()
    }

    @ReactProp(name = "coordinate")
    override fun setCoordinate(annotation: RNMBXPointAnnotation, geoJSONStr: Dynamic) {
        annotation.setCoordinate(toPointGeometry(geoJSONStr.asString())!!)
    }

    @ReactProp(name = "anchor")
    override fun setAnchor(annotation: RNMBXPointAnnotation, map: Dynamic) {
        val mapValue = map.asMap()
        if (mapValue == null) {
            Logger.e("RNMBXPointAnnotationManager", "anchor map is null")
            return
        }
        annotation.setAnchor(mapValue.getDouble("x").toFloat(), mapValue.getDouble("y").toFloat())
    }

    override fun setSelected(
        annotation: RNMBXPointAnnotation,
        value: Dynamic
    ) {
        if (value.isNull) {
            Logger.e("RNMBXPointAnnotationManager", "selected value is null")
            return
        }
        annotation.setReactSelected(value.asBoolean())
    }

    @ReactProp(name = "draggable")
    override fun setDraggable(annotation: RNMBXPointAnnotation, draggable: Dynamic) {
        annotation.setDraggable(draggable.asBoolean())
    }

    @ReactProp(name = "iconOpacity")
    override fun setIconOpacity(annotation: RNMBXPointAnnotation, iconOpacity: Dynamic) {
        annotation.setIconOpacity(if (iconOpacity.isNull) 1.0 else iconOpacity.asDouble())
    }

    @ReactProp(name = "iconSize")
    override fun setIconSize(annotation: RNMBXPointAnnotation, iconSize: Dynamic) {
        annotation.setIconSize(if (iconSize.isNull) 1.0 else iconSize.asDouble())
    }

    companion object {
        const val REACT_CLASS = "RNMBXPointAnnotation"
    }
}