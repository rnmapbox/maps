import MapboxGL from '../src';

describe('Public Interface', () => {
  it('should contain all expected components and utils', () => {
    const actualKeys = Object.keys(MapboxGL);
    const expectedKeys = [
      // components
      'MapView',
      'StyleSheet',
      'Light',
      'PointAnnotation',
      'PointAnnotationManager',
      'MarkerView',
      'Annotation',
      'Callout',
      'Camera',
      'CameraGestureObserver',
      'UserLocation',
      'NativeUserLocation', // deprecated
      'LocationPuck',
      'StyleImport',
      'Viewport',
      'CustomLocationProvider',

      // modules
      'offlineManager',
      'TileStore',
      'offlineManagerLegacy',
      'OfflineCreatePackOptions',
      'snapshotManager',
      'locationManager',

      // layers
      'FillLayer',
      'FillExtrusionLayer',
      'CircleLayer',
      'HeatmapLayer',
      'LineLayer',
      'ModelLayer',
      'SymbolLayer',
      'BackgroundLayer',
      'RasterLayer',
      'RasterParticleLayer',
      'HillshadeLayer',
      'SkyLayer',
      'Terrain',
      'Atmosphere',
      'Snow',
      'Rain',

      // sources
      'VectorSource',
      'ShapeSource',
      'RasterSource',
      'RasterArraySource',
      'ImageSource',
      'RasterDemSource',
      'Images',
      'Image',
      'Models',

      // constants
      'UserTrackingModes', // deprecated
      'UserTrackingMode',
      'UserLocationRenderMode',
      'StyleURL',
      'EventTypes',
      'CameraModes',
      'StyleSource',
      'InterpolationMode',
      'LineJoin',
      'LineCap',
      'LineTranslateAnchor',
      'CirclePitchScale',
      'CircleTranslateAnchor',
      'CirclePitchAlignment',
      'FillExtrusionTranslateAnchor',
      'FillTranslateAnchor',
      'IconRotationAlignment',
      'IconTextFit',
      'IconAnchor',
      'IconTranslateAnchor',
      'IconPitchAlignment',
      'SymbolPlacement',
      'TextAnchor',
      'TextJustify',
      'TextPitchAlignment',
      'TextRotationAlignment',
      'TextTransform',
      'TextTranslateAnchor',
      'LightAnchor',
      'OfflinePackDownloadState',
      'OfflineCallbackName',
      'TileServers',

      // methods
      'setWellKnownTileServer',
      'clearData',
      'setAccessToken',
      'getAccessToken',
      'setWorkerUrl',
      'setTelemetryEnabled',
      'setConnected',
      'setLanguage',
      'setWorldview',
      'normalizeLanguageTag',
      'requestAndroidLocationPermissions',
      'getAnnotationsLayerID',
      'addCustomHeader',
      'removeCustomHeader',

      // animated
      'Animated',

      // classes
      'AnimatedPoint',
      'AnimatedMapPoint',
      'AnimatedCoordinatesArray',
      'AnimatedShape',
      'AnimatedExtractCoordinateFromArray',
      'AnimatedRouteCoordinatesArray',

      // helpers
      'Logger',
      'Style',

      // types
      'OnMapSteadyEvent',

      '__experimental',
    ];
    actualKeys.forEach((key) => expect(expectedKeys).toContain(key));
  });
});
