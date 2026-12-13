import React, { Component } from 'react';
import {
  View,
  StyleSheet,
  NativeModules,
  type ViewProps,
  type NativeSyntheticEvent,
  type NativeMethods,
  type HostComponent,
  type LayoutChangeEvent,
} from 'react-native';
import debounce from 'debounce';

import NativeMapView, {
  type NativeMapViewActual,
} from '../specs/RNMBXMapViewNativeComponent';
import NativeMapViewModule from '../specs/NativeMapViewModule';
import {
  isFunction,
  isAndroid,
  type NativeArg,
  type OrnamentPositonProp,
} from '../utils';
import { getFilter } from '../utils/filterUtils';
import Logger from '../utils/Logger';
import type { FilterExpression } from '../utils/MapboxStyles';
import { type Position } from '../types/Position';
import { type Location } from '../modules/location/locationManager';

import NativeBridgeComponent from './NativeBridgeComponent';

const { RNMBXModule } = NativeModules;
const { EventTypes } = RNMBXModule;

if (RNMBXModule == null) {
  console.error(
    'Native part of Mapbox React Native libraries were not registered properly, double check our native installation guides.',
  );
}

const styles = StyleSheet.create({
  matchParent: { flex: 1 },
});

const defaultStyleURL = RNMBXModule.StyleURL.Street;

export type Point = {
  x: number;
  y: number;
};

type BBox = [number, number, number, number];

export type RegionPayload = {
  zoomLevel: number;
  heading: number;
  animated: boolean;
  /**
   * @deprecated use CameraGestureObserver#onCameraChanged `properties.isUserInteraction` instead. On Android it can stay `true` after a gesture until the map becomes idle.
   */
  isUserInteraction: boolean;
  visibleBounds: GeoJSON.Position[];
  pitch: number;
};

export type ScreenPointPayload = {
  readonly screenPointX: number;
  readonly screenPointY: number;
};

export type GestureSettings = {
  /**
   * Whether double tapping the map with one touch results in a zoom-in animation.
   */
  doubleTapToZoomInEnabled?: boolean;
  /**
   * Whether single tapping the map with two touches results in a zoom-out animation.
   */
  doubleTouchToZoomOutEnabled?: boolean;
  /**
   * By default, gestures rotate and zoom around the center of the gesture. Set
   * this property to rotate and zoom around a fixed point instead, given in
   * points (iOS) / dp (Android) relative to the top-left of the map view.
   * Applies to pinch, rotate, double-tap and two-finger tap zoom.
   * On iOS, pinch ignores the focal point while `pinchPanEnabled` is `true` (the default),
   * so set `pinchPanEnabled: false` to keep pinch anchored to it.
   */
  focalPoint?: { x: number; y: number };
  /**
   * Whether pan/scroll is enabled for the pinch gesture.
   */
  pinchPanEnabled?: boolean;
  /**
   * Whether zoom is enabled for the pinch gesture.
   */
  pinchZoomEnabled?: boolean;
  /**
   * Whether a deceleration animation following a pinch-zoom gesture is enabled. True by default.
   * (Android only)
   */
  pinchZoomDecelerationEnabled?: boolean;
  /**
   * Whether the pitch gesture is enabled.
   */
  pitchEnabled?: boolean;
  /**
   * Whether the quick zoom gesture is enabled.
   */
  quickZoomEnabled?: boolean;
  /**
   * Whether the rotate gesture is enabled.
   */
  rotateEnabled?: boolean;
  /**
   * Whether a deceleration animation following a rotate gesture is enabled. True by default.
   * (Android only)
   */
  rotateDecelerationEnabled?: boolean;
  /**
   * Whether the single-touch pan/scroll gesture is enabled.
   */
  panEnabled?: boolean;
  /**
   * A constant factor that determines how quickly pan deceleration animations happen. Multiplied with the velocity vector once per millisecond during deceleration animations.
   *
   * On iOS Defaults to UIScrollView.DecelerationRate.normal.rawValue
   * On android set to 0 to disable deceleration, and non zero to enabled it.
   */
  panDecelerationFactor?: number;
  /**
   * Whether rotation is enabled for the pinch zoom gesture.
   */
  simultaneousRotateAndPinchZoomEnabled?: boolean;
  /**
   * The amount by which the zoom level increases or decreases during a double-tap-to-zoom-in or double-touch-to-zoom-out gesture. 1.0 by default. Must be positive.
   * (Android only)
   */
  zoomAnimationAmount?: number;
};

/**
 * v10 only
 */
export type MapState = {
  properties: {
    center: GeoJSON.Position;
    bounds: {
      ne: GeoJSON.Position;
      sw: GeoJSON.Position;
    };
    zoom: number;
    heading: number;
    pitch: number;
  };
  gestures: {
    isGestureActive: boolean;
  };
  timestamp?: number;
};

/**
 * label localization settings. `true` is equivalent to current locale.
 */
type LocalizeLabels =
  | {
      /** locale code like `es` or `current` for the device's current locale */
      locale: string;
      /** layer ids to localize. If not specified, all layers will be localized */
      layerIds?: string[];
    }
  | true;

/**
 * A debug drawing of the native map, see `debugOptions`.
 * `terrainWireframe`, `layers2DWireframe` and `layers3DWireframe` are Android only.
 */
export type DebugOption =
  | 'tileBorders'
  | 'parseStatus'
  | 'timestamps'
  | 'collision'
  | 'overdraw'
  | 'stencilClip'
  | 'depthBuffer'
  | 'modelBounds'
  | 'light'
  | 'camera'
  | 'padding'
  | 'terrainWireframe'
  | 'layers2DWireframe'
  | 'layers3DWireframe';

/** What `onMapLoadingError` receives on both platforms; `type` is the Mapbox SDK's error kind. */
export type MapLoadingErrorPayload = {
  error: string;
  type?: 'style' | 'sprite' | 'source' | 'glyphs' | 'tile';
  tileId?: string;
  sourceId?: string;
};

type Props = ViewProps & {
  /**
   * The distance from the edges of the map view’s frame to the edges of the map view’s logical viewport.
   * @deprecated use Camera `padding` instead
   */
  contentInset?: number | number[];

  /**
   * The projection used when rendering the map
   */
  projection?: 'mercator' | 'globe';

  /**
   * Style URL for map - notice, if non is set it _will_ default to `Mapbox.StyleURL.Street`
   */
  styleURL?: string;

  /**
   * StyleJSON for map - according to TileJSON specs: https://github.com/mapbox/tilejson-spec
   */
  styleJSON?: string;

  /**
   * iOS: The preferred frame rate at which the map view is rendered.
   * The default value for this property is MGLMapViewPreferredFramesPerSecondDefault,
   * which will adaptively set the preferred frame rate based on the capability of
   * the user’s device to maintain a smooth experience. This property can be set to arbitrary integer values.
   *
   * Android: The maximum frame rate at which the map view is rendered, but it can't exceed the ability of device hardware.
   * This property can be set to arbitrary integer values.
   */
  preferredFramesPerSecond?: number;

  /**
   * Enable/Disable zoom on the map
   */
  zoomEnabled?: boolean;

  /**
   * Enable/Disable scroll on the map
   */
  scrollEnabled?: boolean;

  /**
   * Enable/Disable pitch on map
   */
  pitchEnabled?: boolean;

  /**
   * Maximum allowed pitch in degrees. Mirrors the Mapbox map option `maxPitch`.
   */
  maxPitch?: number;

  /**
   * Minimum allowed pitch in degrees. Mirrors the Mapbox map option `minPitch`.
   */
  minPitch?: number;

  /**
   * Enable/Disable rotation on map
   */
  rotateEnabled?: boolean;

  /**
   * The Mapbox terms of service, which governs the use of Mapbox-hosted vector tiles and styles,
   * [requires](https://www.mapbox.com/help/how-attribution-works/) these copyright notices to accompany any map that features Mapbox-designed styles, OpenStreetMap data, or other Mapbox data such as satellite or terrain data.
   * If that applies to this map view, do not hide this view or remove any notices from it.
   *
   * You are additionally [required](https://www.mapbox.com/help/how-mobile-apps-work/#telemetry) to provide users with the option to disable anonymous usage and location sharing (telemetry).
   * If this view is hidden, you must implement this setting elsewhere in your app. See our website for [Android](https://www.mapbox.com/android-docs/map-sdk/overview/#telemetry-opt-out) and [iOS](https://www.mapbox.com/ios-sdk/#telemetry_opt_out) for implementation details.
   *
   * Enable/Disable attribution on map. For iOS you need to add MGLMapboxMetricsEnabledSettingShownInApp=YES
   * to your Info.plist
   */
  attributionEnabled?: boolean;

  /**
   * Adds attribution offset, e.g. `{top: 8, left: 8}` will put attribution button in top-left corner of the map. By default on Android, the attribution with information icon (i) will be on the bottom left, while on iOS the mapbox logo will be on bottom left with information icon (i) on bottom right. Read more about mapbox attribution [here](https://docs.mapbox.com/help/getting-started/attribution/)
   */
  attributionPosition?: OrnamentPositonProp;

  /**
   * MapView's tintColor
   */
  tintColor?: string | number[];

  /**
   * Enable/Disable the logo on the map.
   */
  logoEnabled?: boolean;

  /**
   * Adds logo offset, e.g. `{top: 8, left: 8}` will put the logo in top-left corner of the map
   */
  logoPosition?: OrnamentPositonProp;

  /**
   * Enable/Disable the compass from appearing on the map
   */
  compassEnabled?: boolean;

  /**
   * [`mapbox` (v10) implementation only] Enable/Disable if the compass should fade out when the map is pointing north
   */
  compassFadeWhenNorth?: boolean;

  /**
   * [`mapbox` (v10) implementation only] Adds compass offset, e.g. `{top: 8, left: 8}` will put the compass in top-left corner of the map
   */
  compassPosition?: OrnamentPositonProp;

  /**
   * Change corner of map the compass starts at. 0: TopLeft, 1: TopRight, 2: BottomLeft, 3: BottomRight
   */
  compassViewPosition?: number;

  /**
   * Add margins to the compass with x and y values
   */
  compassViewMargins?: Point;

  /**
   * [`mapbox` (v10) implementation only] A string referencing an image key. Requires an `Images` component.
   */
  compassImage?: string;

  /**
   * [`mapbox` (v10) implementation only] Enable/Disable the scale bar from appearing on the map
   */
  scaleBarEnabled?: boolean;

  /**
   * [`mapbox` (v10) implementation only] Adds scale bar offset, e.g. `{top: 8, left: 8}` will put the scale bar in top-left corner of the map
   */
  scaleBarPosition?: OrnamentPositonProp;

  /**
   * Set the scale bar distance units. Defaults to metric.
   */
  scaleBarUnits?: 'metric' | 'imperial' | 'nautical';

  /**
   * [Android only] Enable/Disable use of GLSurfaceView instead of TextureView. Defaults to `true`, or to `false` when `transparent` is set.
   * Only applies when the map is created.
   */
  surfaceView?: boolean;

  /**
   * Renders the map with a transparent background, so views behind the map show through wherever the style's background is transparent or semi-transparent.
   * The style must provide that background itself, e.g. a `background` layer with `background-color: rgba(0,0,0,0)`; maps with regular Mapbox styles stay opaque.
   * Snapshots taken with `takeSnap` keep the transparency.
   *
   * On Android this uses a TextureView, which is slower, uses more memory and lags one frame behind the rest of the UI. It only applies when the map is created and
   * overrides `surfaceView={true}`.
   *
   * Globe fog and atmosphere may not composite correctly over a transparent background.
   */
  transparent?: boolean;

  /**
   * [Android only] Experimental, call requestDisallowInterceptTouchEvent on parent with onTochEvent, this allows touch interaction to work
   * when embedded into a scroll view
   */
  requestDisallowInterceptTouchEvent?: boolean;

  /**
   * Set map's label locale, e.g. `{ "locale": "es" }` will localize labels to Spanish, `{ "locale": "current" }` will localize labels to system locale.
   * Labels are localized on the device for this map only, into `ar`, `de`, `en`, `es`, `fr`, `it`, `ja`, `ko`, `pt`, `ru`, `vi`, `zh-Hans` or `zh-Hant`, and not on the Standard style.
   * For any language Mapbox supports and for the Standard style, use the app-wide `Mapbox.setLanguage`.
   * Removing the prop stops localizing labels from the next style load.
   */
  localizeLabels?: LocalizeLabels;

  /**
   * How map symbols (icons and text) scale with the system text size setting.
   * `'system'` follows the device's text size, from 0.8x up to 2.0x for accessibility sizes.
   * `{ fixed: number }` uses a constant scale factor, recommended range 0.8–2.0.
   * Defaults to `{ fixed: 1.0 }`.
   *
   * @experimental Uses an experimental Mapbox API that may change in a future SDK release.
   */
  symbolScaleBehavior?: 'system' | { fixed: number };

  /**
   * Overrides the glyph URL of the style, so labels use fonts from another glyph server, e.g.
   * `https://example.com/fonts/{fontstack}/{range}.pbf`. It is re-applied on every style load.
   * Removing the prop restores the style's own glyphs from the next style load.
   *
   * @experimental Uses an experimental Mapbox API that may change in a future SDK release.
   */
  styleGlyphURL?: string;

  /**
   * Debug drawings of the native map, e.g. `['tileBorders', 'collision']`:
   * - `tileBorders`: tile boundaries as red lines
   * - `parseStatus`: tile coordinates (x/y/z) in the corner of each tile
   * - `timestamps`: when each tile was loaded
   * - `collision`: symbol collision boxes, for diagnosing label placement
   * - `overdraw`: each draw as a translucent fill, so overdrawn areas stand out
   * - `stencilClip`: the stencil buffer instead of the color buffer
   * - `depthBuffer`: the depth buffer instead of the color buffer
   * - `modelBounds`: bounding boxes of 3D models
   * - `light`: the light conditions of each tile
   * - `camera`: a view with the camera's center, zoom, bearing and pitch
   * - `padding`: the camera padding frame
   * - `terrainWireframe`, `layers2DWireframe`, `layers3DWireframe`: Android only, wireframes of terrain and of 2D and 3D layers
   *
   * Options a platform doesn't support are ignored there with a warning. An empty array or removing the prop turns all of them off.
   */
  debugOptions?: DebugOption[];

  /**
   * Gesture configuration allows to control the user touch interaction.
   */
  gestureSettings?: GestureSettings;

  /**
   * Map press listener, called when a user presses the map.
   * Single taps are reported only after the map rules out a double tap, so `onPress` fires a few hundred milliseconds after the touch.
   * On iOS, setting both `doubleTapToZoomInEnabled` and `quickZoomEnabled` to `false` in `gestureSettings` removes most of this delay; on Android it doesn't.
   */
  onPress?: (
    feature: GeoJSON.Feature<GeoJSON.Point, ScreenPointPayload>,
  ) => void;

  /**
   * Map long press listener, called when a user long presses the map.
   */
  onLongPress?: (
    feature: GeoJSON.Feature<GeoJSON.Point, ScreenPointPayload>,
  ) => void;

  /**
   * <v10 only
   *
   * This event is triggered whenever the currently displayed map region is about to change.
   *
   * @param {PointFeature} feature - The geojson point feature at the camera center, properties contains zoomLevel, visibleBounds
   */
  onRegionWillChange?: (
    feature: GeoJSON.Feature<GeoJSON.Point, RegionPayload>,
  ) => void;

  /**
   *
   * This event is triggered whenever the currently displayed map region is changing.
   * `properties.isUserInteraction` is deprecated, use CameraGestureObserver#onCameraChanged to tell user gestures from programmatic camera changes.
   *
   * @param {PointFeature} feature - The geojson point feature at the camera center, properties contains zoomLevel, visibleBounds
   */
  onRegionIsChanging?: (
    feature: GeoJSON.Feature<GeoJSON.Point, RegionPayload>,
  ) => void;

  /**
   *
   * This event is triggered whenever the currently displayed map region finished changing.
   *
   * @param {PointFeature} feature - The geojson point feature at the camera center, properties contains zoomLevel, visibleBounds
   */
  onRegionDidChange?: (
    feature: GeoJSON.Feature<GeoJSON.Point, RegionPayload>,
  ) => void;

  /**
   * v10 only, replaces onRegionIsChanging
   */
  onCameraChanged?: (state: MapState) => void;

  /**
   * v10 only, replaces onRegionDidChange
   */
  onMapIdle?: (state: MapState) => void;

  /**
   * This event is triggered when the map is about to start loading a new map style.
   */
  onWillStartLoadingMap?: () => void;

  /**
   * This is triggered when the map has successfully loaded a new map style.
   */
  onDidFinishLoadingMap?: () => void;

  /**
   * This event is triggered when the map has failed to load a new map style. On v10 it's deprecated and replaced by onMapLoadingError
   * @deprecated use onMapLoadingError
   */
  onDidFailLoadingMap?: () => void;

  /**
   * This event is tiggered when there is an error during map load. V10 only, replaces onDidFailLoadingMap, might be called multiple times and not exclusive with onDidFinishLoadingMap.
   */
  onMapLoadingError?: (payload?: MapLoadingErrorPayload) => void;

  /**
   * This event is triggered when the map will start rendering a frame.
   */
  onWillStartRenderingFrame?: () => void;

  /**
   * This event is triggered when the map finished rendering a frame.
   */
  onDidFinishRenderingFrame?: () => void;

  /**
   * This event is triggered when the map fully finished rendering a frame.
   */
  onDidFinishRenderingFrameFully?: () => void;

  /**
   * This event is triggered when the map will start rendering the map.
   */
  onWillStartRenderingMap?: () => void;

  /**
   * This event is triggered when the map finished rendering the map.
   */
  onDidFinishRenderingMap?: () => void;

  /**
   * This event is triggered when the map fully finished rendering the map.
   */
  onDidFinishRenderingMapFully?: () => void;

  /**
   * This event is triggered when the user location is updated.
   */
  onUserLocationUpdate?: (feature: Location) => void;

  /**
   * This event is triggered when a style has finished loading.
   */
  onDidFinishLoadingStyle?: () => void;

  /**
   * The emitted frequency of regionwillchange events
   */
  regionWillChangeDebounceTime?: number;

  /**
   * The emitted frequency of regiondidchange events
   */
  regionDidChangeDebounceTime?: number;

  /**
   * Set to true to deselect any selected annotation when the map is tapped. If set to true you will not receive
   * the onPress event for the taps that deselect the annotation. Default is false.
   */
  deselectAnnotationOnTap?: boolean;

  /**
   * @private Experimental support for custom MapView instances
   */
  mapViewImpl?: string;

  /**
   * @private Experimental support for custom MapView instances
   */
  _nativeImpl?: NativeMapViewActual;
};

const CallbablePropKeys = [
  'onRegionWillChange',
  'onRegionIsChanging',
  'onRegionDidChange',
  'onUserLocationUpdate',
  'onWillStartLoadingMap',
  'onMapLoadingError',
  'onDidFinishLoadingMap',
  'onDidFailLoadingMap',
  'onWillStartRenderingFrame',
  'onDidFinishRenderingFrame',
  'onDidFinishRenderingFrameFully',
  'onWillStartRenderingMap',
  'onDidFinishRenderingMap',
  'onDidFinishRenderingMapFully',
  'onDidFinishLoadingStyle',
  'onMapIdle',
  'onCameraChanged',
] as const;

type CallbablePropKeys = typeof CallbablePropKeys[number];

type CallbablePropKeysWithoutOn = CallbablePropKeys extends `on${infer C}`
  ? C
  : never;

type Debounced<F> = F & { clear(): void; flush(): void };

/**
 * MapView renders an interactive Mapbox map in a React Native app on iOS and Android.
 * It is the root component of a map: add a Camera, sources, layers, annotations and the user location as its children.
 */
class MapView extends NativeBridgeComponent(
  React.PureComponent<Props>,
  NativeMapViewModule,
) {
  static defaultProps: Props = {
    scrollEnabled: true,
    pitchEnabled: true,
    rotateEnabled: true,
    attributionEnabled: true,
    compassEnabled: false,
    compassFadeWhenNorth: false,
    logoEnabled: true,
    scaleBarEnabled: true,
    requestDisallowInterceptTouchEvent: false,
    regionWillChangeDebounceTime: 10,
    regionDidChangeDebounceTime: 500,
  };

  deprecationLogged: {
    contentInset: boolean;
    regionDidChange: boolean;
    regionIsChanging: boolean;
  } = {
    contentInset: false,
    regionDidChange: false,
    regionIsChanging: false,
  };
  logger: Logger;
  _onDebouncedRegionWillChange: Debounced<
    (
      payload: GeoJSON.Feature<
        GeoJSON.Point,
        RegionPayload & { isAnimatingFromUserInteraction: boolean }
      >,
    ) => void
  >;
  _onDebouncedRegionDidChange: Debounced<
    (
      payload: GeoJSON.Feature<
        GeoJSON.Point,
        RegionPayload & { isAnimatingFromUserInteraction: boolean }
      >,
    ) => void
  >;
  _nativeRef?: RNMBXMapViewRefType;
  state: {
    isReady: boolean | null;
    region: null;
    width: number;
    height: number;
    isUserInteraction: boolean;
  };

  constructor(props: Props) {
    super(props);

    this.logger = Logger.sharedInstance();
    this.logger.start();

    this.state = {
      isReady: null,
      region: null,
      width: 0,
      height: 0,
      isUserInteraction: false,
    };

    this._onPress = this._onPress.bind(this);
    this._onLongPress = this._onLongPress.bind(this);
    this._onChange = this._onChange.bind(this);
    this._onLayout = this._onLayout.bind(this);
    this._onCameraChanged = this._onCameraChanged.bind(this);

    // debounced map change methods
    this._onDebouncedRegionWillChange = debounce(
      this._onRegionWillChange.bind(this),
      props.regionWillChangeDebounceTime,
      { immediate: true },
    );

    this._onDebouncedRegionDidChange = debounce(
      this._onRegionDidChange.bind(this),
      props.regionDidChangeDebounceTime,
    );
  }

  componentDidMount() {
    this._setHandledMapChangedEvents(this.props);
  }

  componentWillUnmount() {
    this._onDebouncedRegionWillChange.clear();
    this._onDebouncedRegionDidChange.clear();
    this.logger.stop();
  }

  componentDidUpdate(prevProps: Props) {
    const callbackProps = CallbablePropKeys;

    const hasCallbackPropsChanged = callbackProps.some(
      (propName) => prevProps[propName] !== this.props[propName],
    );

    if (hasCallbackPropsChanged) {
      this._setHandledMapChangedEvents(this.props);
    }
  }

  _setHandledMapChangedEvents(props: Props) {
    const events: string[] = [];

    function addIfHasHandler(name: CallbablePropKeysWithoutOn) {
      if (props[`on${name}`] != null) {
        if (EventTypes[name] == null) {
          if (name === 'DidFailLoadingMap') {
            console.warn(
              `rnmapbox maps: on${name} is deprecated, please use onMapLoadingError`,
            );
          } else {
            console.warn(`rnmapbox maps: ${name} is not supported`);
          }
        } else {
          events.push(EventTypes[name]);
          return true;
        }
      }
      return false;
    }

    addIfHasHandler('RegionWillChange');
    addIfHasHandler('RegionIsChanging');
    addIfHasHandler('RegionDidChange');
    addIfHasHandler('UserLocationUpdate');
    addIfHasHandler('WillStartLoadingMap');
    addIfHasHandler('DidFinishLoadingMap');
    addIfHasHandler('MapLoadingError');
    addIfHasHandler('DidFailLoadingMap');
    addIfHasHandler('WillStartRenderingFrame');
    addIfHasHandler('DidFinishRenderingFrame');
    addIfHasHandler('DidFinishRenderingFrameFully');
    addIfHasHandler('WillStartRenderingMap');
    addIfHasHandler('DidFinishRenderingMap');
    addIfHasHandler('DidFinishRenderingMapFully');
    addIfHasHandler('DidFinishLoadingStyle');

    addIfHasHandler('CameraChanged');
    addIfHasHandler('MapIdle');

    if (addIfHasHandler('RegionDidChange')) {
      if (!this.deprecationLogged.regionDidChange) {
        console.warn(
          'onRegionDidChange is deprecated and will be removed in next release - please use onMapIdle. https://github.com/rnmapbox/maps/wiki/Deprecated-RegionIsDidChange',
        );
        this.deprecationLogged.regionDidChange = true;
      }
      if (props.onMapIdle) {
        console.warn(
          'rnmapbox/maps: only one of MapView.onRegionDidChange or onMapIdle is supported',
        );
      }
    }
    if (addIfHasHandler('RegionIsChanging')) {
      if (!this.deprecationLogged.regionIsChanging) {
        console.warn(
          'onRegionIsChanging is deprecated and will be removed in next release - please use onCameraChanged. https://github.com/rnmapbox/maps/wiki/Deprecated-RegionIsDidChange',
        );
        this.deprecationLogged.regionIsChanging = true;
      }
      if (props.onCameraChanged) {
        console.warn(
          'rnmapbox/maps: only one of MapView.onRegionIsChanging or onCameraChanged is supported',
        );
      }
    }

    if (props.onRegionWillChange) {
      console.warn(
        'onRegionWillChange is deprecated and will be removed in v10 - please use onRegionIsChanging',
      );
    }

    this._runNativeMethodDetached(
      'setHandledMapChangedEvents',
      this._nativeRef,
      [events],
    );
  }

  /**
   * Converts a geographic coordinate to a screen coordinate relative to the map view.
   *
   * @example
   * const longitude = 144.949901;
   * const latitude = -37.817070;
   * const [x, y] = await this._map.getPointInView([longitude, latitude]);
   *
   * @param {Position} coordinate - A point expressed in the map view's coordinate system `[longitude, latitude]`.
   * @return {Position} A point expressed in screen coordinates relative to the map view `[x, y]`.
   */
  async getPointInView(coordinate: Position): Promise<Position> {
    const res = await this._runNative<{ pointInView: Position }>(
      'getPointInView',
      [coordinate],
    );
    return res.pointInView;
  }

  /**
   * Converts a screen coordinate relative to the map view to a geographic coordinate.
   *
   * @example
   * const x = 100; const y = 100;
   * const [longitude, latitude] = await this._map.getCoordinateFromView([x, y]);
   *
   * @param {Position} point - A point expressed in screen coordinates relative to the map view `[x, y]`.
   * @return {Position} A point expressed in the map view's coordinate system `[longitude, latitude]`.
   */
  async getCoordinateFromView(point: Position): Promise<Position> {
    const res = await this._runNative<{ coordinateFromView: Position }>(
      'getCoordinateFromView',
      [point],
    );
    return res.coordinateFromView;
  }

  /**
   * The coordinate bounds of the map viewport.
   *
   * @example
   * const [[rightLon, topLat], [leftLon, bottomLat]] = await this._map.getVisibleBounds();
   *
   * @return {[Position, Position]} The geographic coordinate bounds of the map viewport `[[rightLon, topLat], [leftLon, bottomLat]]`.
   */
  async getVisibleBounds(): Promise<[Position, Position]> {
    const res = await this._runNative<{ visibleBounds: [Position, Position] }>(
      'getVisibleBounds',
    );
    return res.visibleBounds;
  }

  /**
   * Returns an array of rendered map features that intersect with a given point.
   *
   * @example
   * const x = 30; const y = 40;
   * this._map.queryRenderedFeaturesAtPoint([x, y], ['==', 'type', 'Point'], ['id1', 'id2'])
   *
   * @param  {Position} coordinate - A point expressed in the map view’s coordinate system `[x, y]`;
   * @param  {FilterExpression | []} filter - A set of strings that correspond to the names of layers defined in the current style. Only the features contained in these layers are included in the returned array.
   * @param  {string[]} layerIDs - A array of layer IDs by which to filter the features.
   * @return {FeatureCollection}  A GeoJSON feature collection containing the query results.
   */

  async queryRenderedFeaturesAtPoint(
    coordinate: Position,
    filter: FilterExpression | [] = [],
    layerIDs: string[] = [],
  ): Promise<GeoJSON.FeatureCollection | undefined> {
    if (!coordinate || coordinate.length < 2) {
      throw new Error('Must pass in valid coordinate[lng, lat]');
    }

    const res = await this._runNative<{ data: GeoJSON.FeatureCollection }>(
      'queryRenderedFeaturesAtPoint',
      [coordinate, getFilter(filter), layerIDs],
    );

    if (isAndroid()) {
      return JSON.parse(res.data as unknown as string);
    }

    return res.data as GeoJSON.FeatureCollection;
  }

  /**
   * Returns an array of rendered map features that intersect with the given rectangle,
   * restricted to the given style layers and filtered by the given predicate. In v10,
   * passing an empty array will query the entire visible bounds of the map.
   *
   * @example
   * const left = 40; const top = 30;
   * const right = 10; const bottom = 20;
   * this._map.queryRenderedFeaturesInRect([top, left, bottom, right], ['==', 'type', 'Point'], ['id1', 'id2'])
   *
   * @param  {BBox | []} bbox - A rectangle expressed in density-independent screen coordinates relative to the map view `[top, left, bottom, right]` or `[minY, minX, maxY, maxX]` (not geographic coordinates). An empty array queries the visible map area.
   * @param  {FilterExpression} filter - An array of strings that correspond to the names of layers defined in the current style. Only the features contained in these layers are included in the returned array.
   * @param  {string[] | null} layerIDs -  A array of layer IDs by which to filter the features.
   * @return {FeatureCollection} A GeoJSON feature collection containing the query results.
   */
  async queryRenderedFeaturesInRect(
    bbox: BBox | [],
    filter: FilterExpression | [] = [],
    layerIDs: string[] | null = null,
  ): Promise<GeoJSON.FeatureCollection | undefined> {
    if (bbox != null && (bbox.length === 4 || bbox.length === 0)) {
      const res = await this._runNative<{ data: GeoJSON.FeatureCollection }>(
        'queryRenderedFeaturesInRect',
        [bbox, getFilter(filter), layerIDs],
      );

      if (isAndroid()) {
        return JSON.parse(res.data as unknown as string);
      }

      return res.data;
    } else {
      throw new Error(
        'Must pass in a valid bounding box: [top, left, bottom, right]. An empty array [] is also acceptable in v10.',
      );
    }
  }

  /**
   * Returns an array of GeoJSON Feature objects representing features within the specified vector tile or GeoJSON source that satisfy the query parameters.
   *
   * @example
   * this._map.querySourceFeatures('your-source-id', [], ['your-source-layer'])
   *
   * @param  {String} sourceId - Style source identifier used to query for source features.
   * @param  {FilterExpression | []} filter - A filter to limit query results.
   * @param  {string[]} sourceLayerIDs - The name of the source layers to query. For vector tile sources, this parameter is required. For GeoJSON sources, it is ignored.
   * @return {FeatureCollection} A GeoJSON feature collection.
   */
  async querySourceFeatures(
    sourceId: string,
    filter: FilterExpression | [] = [],
    sourceLayerIDs: string[] = [],
  ): Promise<GeoJSON.FeatureCollection> {
    const args = [sourceId, getFilter(filter), sourceLayerIDs];
    const res = await this._runNative<{ data: GeoJSON.FeatureCollection }>(
      'querySourceFeatures',
      args,
    );

    if (isAndroid()) {
      return JSON.parse(res.data as unknown as string);
    }

    return res.data;
  }

  /**
   * Returns the rendered features of a style featureset in the visible map.
   * Layers inside a style import, such as the labels of Mapbox Standard, can be queried only this way.
   *
   * @example
   * this._map.queryRenderedFeaturesetFeatures('place-labels', 'basemap')
   *
   * @param  {string} featuresetId - The featureset to query, such as `place-labels` in Mapbox Standard.
   * @param  {string} importId - The style import that defines the featureset, such as `basemap`. Omit it for a featureset of the root style.
   * @return {FeatureCollection} The features, each with the featureset's properties.
   */
  async queryRenderedFeaturesetFeatures(
    featuresetId: string,
    importId?: string,
  ): Promise<GeoJSON.FeatureCollection> {
    const res = await this._runNative<{ data: GeoJSON.FeatureCollection }>(
      'queryRenderedFeaturesetFeatures',
      [featuresetId, importId ?? null],
    );

    if (isAndroid()) {
      return JSON.parse(res.data as unknown as string);
    }

    return res.data;
  }

  /**
   * Map camera will perform updates based on provided config. Deprecated use Camera#setCamera.
   * @deprecated use Camera#setCamera
   */
  setCamera() {
    console.warn(
      'MapView.setCamera is deprecated - please use Camera#setCamera',
    );
  }

  _runNative<ReturnType>(
    methodName: string,
    args: NativeArg[] = [],
  ): Promise<ReturnType> {
    return super._runNativeMethod<typeof RNMBXMapView, ReturnType>(
      methodName,

      // @ts-ignore TODO: fix types
      this._nativeRef as HostComponent<NativeProps> | undefined,
      args,
    );
  }

  /**
   * Takes snapshot of map with current tiles and returns a Base64-encoded PNG image,
   * or an file-system URI to a temporary PNG file if `writeToDisk` is `true`.
   *
   * @param  {boolean} writeToDisk If `true`, creates a temporary PNG file and returns a file-system URI, otherwise returns a Base64-encoded PNG image. (Defaults to `false`)
   * @return {string} A a Base64-encoded PNG image or a file-system URI to a temporary PNG file.
   */
  async takeSnap(writeToDisk = false): Promise<string> {
    const res = await this._runNative<{ uri: string }>('takeSnap', [
      writeToDisk,
    ]);
    return res.uri;
  }

  /**
   * Returns the current zoom of the map view.
   *
   * @example
   * const zoom = await this._map.getZoom();
   *
   * @return {number} The current zoom of the map view.
   */

  async getZoom(): Promise<number> {
    const res = await this._runNative<{ zoom: number }>('getZoom');
    return res.zoom;
  }

  /**
   * Returns the map's center point expressed as geographic coordinates `[longitude, latitude]`.
   *
   * @example
   * const center = await this._map.getCenter();
   *
   * @return {Position} The map's center point expressed as geographic coordinates `[longitude, latitude]`.
   */
  async getCenter(): Promise<Position> {
    const res = await this._runNative<{ center: Position }>('getCenter');
    return res.center;
  }

  /**
   *
   * Clears temporary map data from the data path defined in the given resource
   * options. Useful to reduce the disk usage or in case the disk cache contains
   * invalid data.
   *
   * v10 only
   */
  async clearData(): Promise<void> {
    await this._runNative<void>('clearData');
  }

  /**
   * Queries the currently loaded data for elevation at a geographical location.
   * The elevation is returned in meters relative to mean sea-level.
   * Returns null if terrain is disabled or if terrain data for the location hasn't been loaded yet.
   *
   * @param {Position} coordinate - The geographic coordinates `[longitude, latitude]` at which to query elevation.
   * @return {number} Elevation in meters relative to mean sea-level.
   */
  async queryTerrainElevation(coordinate: Position): Promise<number> {
    const res = await this._runNative<{ data: number }>(
      'queryTerrainElevation',
      [coordinate],
    );
    return res.data;
  }

  /**
   * Sets the visibility of all the layers referencing the specified `sourceLayerId` and/or `sourceId`
   *
   * @example
   * await this._map.setSourceVisibility(false, 'composite', 'building')
   *
   * @param {boolean} visible - Visibility of the layers
   * @param {string} sourceId - Target source identifier (e.g. 'composite')
   * @param {string | null} sourceLayerId - Target source-layer identifier (e.g. 'building'). If `null`, the change affects all layers in the target source.
   */
  setSourceVisibility(
    visible: boolean,
    sourceId: string,
    sourceLayerId: string | null = null,
  ) {
    this._runNativeMethodDetached('setSourceVisibility', this._nativeRef, [
      visible,
      sourceId,
      sourceLayerId,
    ]);
  }

  /**
   * Sets a property of a style layer, e.g. one coming from `styleURL`.
   * Mirrors the Mapbox SDK's `setStyleLayerProperty`; rejects if the layer or property is invalid.
   *
   * @example
   * await this._map.setStyleLayerProperty('building', 'visibility', 'none')
   *
   * @param {string} layerId Style layer identifier.
   * @param {string} property Layout or paint property name, e.g. `visibility` or `fill-color`.
   * @param {NativeArg} value Property value, which can be an expression.
   */
  async setStyleLayerProperty(
    layerId: string,
    property: string,
    value: NativeArg,
  ): Promise<void> {
    await this._runNative<void>('setStyleLayerProperty', [
      layerId,
      property,
      { value },
    ]);
  }

  /**
   * Updates the state map of a feature within a style source.
   *
   * Updates entries in the state map of a given feature within a style source.
   * Only entries listed in the `state` will be updated.
   * An entry in the feature state map that is not listed in `state` will retain its previous value.
   *
   * @param {string} featureId Identifier of the feature whose state should be updated.
   * @param {[k: string]: NativeArg} state Map of entries to update with their respective new values.
   * @param {string} sourceId Style source identifier.
   * @param {string | null} sourceLayerId Style source layer identifier (for multi-layer sources such as vector sources).
   */
  async setFeatureState(
    featureId: string,
    state: { [k: string]: NativeArg },
    sourceId: string,
    sourceLayerId: string | null = null,
  ): Promise<void> {
    await this._runNative<void>('setFeatureState', [
      featureId,
      state,
      sourceId,
      sourceLayerId,
    ]);
  }

  /**
   * Returns the state map of a feature within a style source.
   *
   * @param {string} featureId Identifier of the feature whose state should be queried.
   * @param {string} sourceId Style source identifier.
   * @param {string | null} sourceLayerId Style source layer identifier (for multi-layer sources such as vector sources).
   */
  async getFeatureState(
    featureId: string,
    sourceId: string,
    sourceLayerId: string | null = null,
  ): Promise<Readonly<Record<string, unknown>>> {
    const res = await this._runNative<{
      featureState: Readonly<Record<string, unknown>>;
    }>('getFeatureState', [featureId, sourceId, sourceLayerId]);
    return res.featureState;
  }

  /**
   * Removes entries from a feature state object.
   *
   * Removes a specified property or all properties from a feature’s state object,
   * depending on the value of `stateKey`.
   *
   * @param {string} featureId Identifier of the feature whose state should be removed.
   * @param {string | null} stateKey The name of the property to remove. If `null`, all feature’s state object properties are removed.
   * @param {string} sourceId Style source identifier.
   * @param {string | null} sourceLayerId Style source layer identifier (for multi-layer sources such as vector sources).
   */
  async removeFeatureState(
    featureId: string,
    stateKey: string | null,
    sourceId: string,
    sourceLayerId: string | null = null,
  ): Promise<void> {
    await this._runNative<void>('removeFeatureState', [
      featureId,
      stateKey,
      sourceId,
      sourceLayerId,
    ]);
  }

  _decodePayload<T>(payload: T | string): T {
    if (typeof payload === 'string') {
      return JSON.parse(payload);
    } else {
      return payload;
    }
  }

  _onPress(
    e: NativeSyntheticEvent<{
      payload: GeoJSON.Feature<GeoJSON.Point, ScreenPointPayload> | string;
    }>,
  ) {
    if (isFunction(this.props.onPress)) {
      this.props.onPress(this._decodePayload(e.nativeEvent.payload));
    }
  }

  _onLongPress(
    e: NativeSyntheticEvent<{
      payload: GeoJSON.Feature<GeoJSON.Point, ScreenPointPayload> | string;
    }>,
  ) {
    if (isFunction(this.props.onLongPress)) {
      this.props.onLongPress(this._decodePayload(e.nativeEvent.payload));
    }
  }

  _onRegionWillChange(
    payload: GeoJSON.Feature<
      GeoJSON.Point,
      RegionPayload & { isAnimatingFromUserInteraction: boolean }
    >,
  ) {
    if (isFunction(this.props.onRegionWillChange)) {
      this.props.onRegionWillChange(payload);
    }
    this.setState({
      isUserInteraction: payload.properties.isUserInteraction,
      isAnimatingFromUserInteraction:
        payload.properties.isAnimatingFromUserInteraction,
    });
  }

  _onRegionDidChange(payload: GeoJSON.Feature<GeoJSON.Point, RegionPayload>) {
    if (isFunction(this.props.onRegionDidChange)) {
      this.props.onRegionDidChange(payload);
    }
    this.setState({ region: payload });
  }

  _onCameraChanged(e: NativeSyntheticEvent<{ payload: MapState | string }>) {
    this.props.onCameraChanged?.(this._decodePayload(e.nativeEvent.payload));
  }

  _onChange(
    e: NativeSyntheticEvent<{
      type: string;
      payload:
        | GeoJSON.Feature<
            GeoJSON.Point,
            RegionPayload & { isAnimatingFromUserInteraction: boolean }
          >
        | string;
    }>,
  ) {
    const { regionWillChangeDebounceTime, regionDidChangeDebounceTime } =
      this.props;
    const { type } = e.nativeEvent;
    const payload = this._decodePayload(e.nativeEvent.payload);

    let propName: CallbablePropKeys | '' = '';
    let deprecatedPropName: CallbablePropKeys | '' = '';

    switch (type) {
      case EventTypes.RegionWillChange:
        if (regionWillChangeDebounceTime && regionWillChangeDebounceTime > 0) {
          this._onDebouncedRegionWillChange(payload);
        } else {
          propName = 'onRegionWillChange';
        }
        break;
      case EventTypes.RegionIsChanging:
        propName = 'onRegionIsChanging';
        break;
      case EventTypes.RegionDidChange:
        if (regionDidChangeDebounceTime && regionDidChangeDebounceTime > 0) {
          this._onDebouncedRegionDidChange(payload);
        } else {
          propName = 'onRegionDidChange';
        }
        break;
      case EventTypes.CameraChanged:
        propName = 'onCameraChanged';
        break;
      case EventTypes.MapIdle:
        propName = 'onMapIdle';
        break;
      case EventTypes.UserLocationUpdated:
        propName = 'onUserLocationUpdate';
        break;
      case EventTypes.WillStartLoadingMap:
        propName = 'onWillStartLoadingMap';
        break;
      case EventTypes.DidFinishLoadingMap:
        propName = 'onDidFinishLoadingMap';
        break;
      case EventTypes.DidFailLoadingMap:
        propName = 'onDidFailLoadingMap';
        break;
      case EventTypes.MapLoadingError:
        propName = 'onMapLoadingError';
        deprecatedPropName = 'onDidFailLoadingMap';
        break;
      case EventTypes.WillStartRenderingFrame:
        propName = 'onWillStartRenderingFrame';
        break;
      case EventTypes.DidFinishRenderingFrame:
        propName = 'onDidFinishRenderingFrame';
        break;
      case EventTypes.DidFinishRenderingFrameFully:
        propName = 'onDidFinishRenderingFrameFully';
        break;
      case EventTypes.WillStartRenderingMap:
        propName = 'onWillStartRenderingMap';
        break;
      case EventTypes.DidFinishRenderingMap:
        propName = 'onDidFinishRenderingMap';
        break;
      case EventTypes.DidFinishRenderingMapFully:
        propName = 'onDidFinishRenderingMapFully';
        break;
      case EventTypes.DidFinishLoadingStyle:
        propName = 'onDidFinishLoadingStyle';
        break;
      default:
        console.warn('Unhandled event callback type', type);
    }

    if (propName !== '') {
      this._handleOnChange(propName, payload);
    }
    if (deprecatedPropName !== '') {
      this._handleOnChange(deprecatedPropName, payload);
    }
  }

  _onLayout(e: LayoutChangeEvent) {
    this.setState({
      isReady: true,
      width: e.nativeEvent.layout.width,
      height: e.nativeEvent.layout.height,
    });
  }

  _handleOnChange(propName: CallbablePropKeys, payload: object) {
    const func = this.props[propName] as (payload: object) => void;
    if (func && isFunction(func)) {
      func(payload);
    }
  }

  _getContentInset() {
    if (!this.props.contentInset) {
      return;
    }

    if (!this.deprecationLogged.contentInset) {
      console.warn(
        '@rnmapbox/maps: contentInset is deprecated, use Camera padding instead.',
      );
      this.deprecationLogged.contentInset = true;
    }

    if (!Array.isArray(this.props.contentInset)) {
      return [this.props.contentInset];
    }

    return this.props.contentInset;
  }

  _setNativeRef(nativeRef: RNMBXMapViewRefType | null) {
    if (nativeRef != null) {
      this._nativeRef = nativeRef;
      super._runPendingNativeMethods(nativeRef);
    }
  }

  setNativeProps(props: NativeProps) {
    if (this._nativeRef) {
      this._nativeRef.setNativeProps(props);
    }
  }

  _setStyleURL(props: Props) {
    // user set a styleURL, no need to alter props
    if (props.styleURL) {
      return;
    }

    // user set styleJSON pass it to styleURL
    if (props.styleJSON && !props.styleURL) {
      props.styleURL = props.styleJSON;
    }

    // user neither set styleJSON nor styleURL
    // set defaultStyleUrl
    if (!props.styleJSON || !props.styleURL) {
      props.styleURL = defaultStyleURL;
    }
  }

  _setLocalizeLabels(props: Props) {
    if (typeof props.localizeLabels === 'boolean') {
      props.localizeLabels = {
        locale: 'current',
      };
    }
  }

  render() {
    const props = {
      ...this.props,
      contentInset: this._getContentInset(),
      style: styles.matchParent,
    };

    this._setStyleURL(props);
    this._setLocalizeLabels(props);

    const callbacks = {
      ref: (nativeRef: RNMBXMapViewRefType | null) =>
        this._setNativeRef(nativeRef),
      onPress: this._onPress,
      onLongPress: this._onLongPress,
      onMapChange: this._onChange,
      onCameraChanged: this._onCameraChanged,
    };

    let mapView = null;
    if (this.state.isReady) {
      if (props._nativeImpl) {
        // @ts-ignore - Complex native component prop type mismatch with React Native's new type system
        // The custom _nativeImpl prop structure doesn't align with the strict NativeProps typing
        mapView = <props._nativeImpl {...props} {...callbacks} />;
      } else {
        mapView = (
          // @ts-ignore - Native component prop type incompatibility with React Native's strict typing
          // Props are correct at runtime but TypeScript can't verify the complex union type
          <RNMBXMapView {...props} {...callbacks}>
            {this.props.children}
          </RNMBXMapView>
        );
      }
    }

    return (
      <View
        onLayout={this._onLayout}
        style={this.props.style}
        testID={mapView ? undefined : this.props.testID}
      >
        {mapView}
      </View>
    );
  }
}

type NativeProps = Omit<
  Props,
  'onPress' | 'onLongPress' | 'onCameraChanged'
> & {
  onPress?: (
    event: NativeSyntheticEvent<{ type: string; payload: string }>,
  ) => void;
  onLongPress?: (
    event: NativeSyntheticEvent<{ type: string; payload: string }>,
  ) => void;
  onCameraChanged?: (
    event: NativeSyntheticEvent<{ type: string; payload: string }>,
  ) => void;
};

type RNMBXMapViewRefType = Component<NativeProps> & Readonly<NativeMethods>;

const RNMBXMapView = NativeMapView as NativeMapViewActual;

export default MapView;
