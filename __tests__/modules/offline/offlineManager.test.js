import { NativeModules, Platform } from 'react-native';

import MapboxGL from '../../../src';
import { OfflineModuleEventEmitter } from '../../../src/modules/offline/offlineManager';

describe('offlineManager', () => {
  const packOptions = {
    name: 'test',
    styleURL: 'mapbox://fake-style-url',
    bounds: [
      [0, 1],
      [2, 3],
    ],
    minZoom: 1,
    maxZoom: 22,
  };

  const mockOnProgressEvent = {
    type: 'offlinestatus',
    payload: {
      name: packOptions.name,
      state: MapboxGL.OfflinePackDownloadState.Active,
      progress: 50.0,
    },
  };

  const mockOnProgressCompleteEvent = {
    type: 'offlinestatus',
    payload: {
      name: packOptions.name,
      state: MapboxGL.OfflinePackDownloadState.Complete,
      progress: 100.0,
    },
  };

  const mockErrorEvent = {
    type: 'offlineerror',
    payload: {
      name: packOptions.name,
      message: 'unit test error',
    },
  };

  afterEach(async () => {
    const packs = await MapboxGL.offlineManager.getPacks();
    for (const pack of packs) {
      await MapboxGL.offlineManager.deletePack(pack.name);
    }

    jest.clearAllMocks();
  });

  it('should create pack', async () => {
    let offlinePack = await MapboxGL.offlineManager.getPack(packOptions.name);
    expect(offlinePack).toBeFalsy();

    await MapboxGL.offlineManager.createPack(packOptions);
    offlinePack = await MapboxGL.offlineManager.getPack(packOptions.name);
    expect(offlinePack).toBeTruthy();
  });

  it('should delete pack', async () => {
    await MapboxGL.offlineManager.createPack(packOptions);
    let offlinePack = await MapboxGL.offlineManager.getPack(packOptions.name);
    expect(offlinePack).toBeTruthy();

    await MapboxGL.offlineManager.deletePack(packOptions.name);
    offlinePack = await MapboxGL.offlineManager.getPack(packOptions.name);
    expect(offlinePack).toBeFalsy();
  });

  it('should get a style pack', async () => {
    const stylePack = {
      styleURI: 'mapbox://styles/mapbox/streets-v12',
      requiredResourceCount: 2,
      completedResourceCount: 1,
      completedResourceSize: 10,
    };
    const spy = jest
      .spyOn(NativeModules.RNMBXOfflineModule, 'getStylePack')
      .mockResolvedValueOnce(stylePack);
    await expect(
      MapboxGL.offlineManager.getStylePack(stylePack.styleURI),
    ).resolves.toEqual(stylePack);
    expect(spy).toHaveBeenCalledWith(stylePack.styleURI);
    spy.mockRestore();
  });

  it('should return undefined when there is no style pack', async () => {
    await expect(
      MapboxGL.offlineManager.getStylePack('mapbox://styles/mapbox/none'),
    ).resolves.toBeUndefined();
  });

  it('should have no packs after resetDatabase', async () => {
    NativeModules.RNMBXOfflineModule.resetDatabase = jest.fn();
    await MapboxGL.offlineManager.createPack(packOptions);

    await MapboxGL.offlineManager.resetDatabase();

    expect(await MapboxGL.offlineManager.getPacks()).toEqual([]);
  });

  it('should keep a created pack until it is removed natively', async () => {
    const getNames = async () =>
      (await MapboxGL.offlineManager.getPacks()).map((pack) => pack.name);
    await MapboxGL.offlineManager.createPack(packOptions);
    expect(await getNames()).toEqual([packOptions.name]);

    const spy = jest
      .spyOn(NativeModules.RNMBXOfflineModule, 'getPacks')
      .mockResolvedValueOnce([
        { metadata: JSON.stringify({ name: packOptions.name }) },
      ]);
    expect(await getNames()).toEqual([packOptions.name]);
    expect(await getNames()).toEqual([]);
    spy.mockRestore();
  });

  it('should migrate offline cache', async () => {
    const spy = jest.spyOn(
      NativeModules.RNMBXOfflineModule,
      'migrateOfflineCache',
    );
    await MapboxGL.offlineManager.migrateOfflineCache();
    expect(spy).toHaveBeenCalled();
  });

  it('should set max tile count limit', () => {
    const expectedLimit = 2000;
    const spy = jest.spyOn(
      NativeModules.RNMBXOfflineModule,
      'setTileCountLimit',
    );
    MapboxGL.offlineManager.setTileCountLimit(expectedLimit);
    expect(spy).toHaveBeenCalledWith(expectedLimit);
    spy.mockRestore();
  });

  it('should set progress event throttle value', () => {
    const expectedThrottleValue = 500;
    const spy = jest.spyOn(
      NativeModules.RNMBXOfflineModule,
      'setProgressEventThrottle',
    );
    MapboxGL.offlineManager.setProgressEventThrottle(expectedThrottleValue);
    expect(spy).toHaveBeenCalledWith(expectedThrottleValue);
    spy.mockRestore();
  });

  describe('Events', () => {
    it('should subscribe to native events', async () => {
      const spy = jest.spyOn(OfflineModuleEventEmitter, 'addListener');
      const noop = () => {};
      await MapboxGL.offlineManager.createPack(packOptions, noop, noop);
      expect(spy).toHaveBeenCalledTimes(2);
      spy.mockClear();
    });

    it('should call progress listener', async () => {
      const listener = jest.fn();
      await MapboxGL.offlineManager.createPack(packOptions, listener);
      const expectedOfflinePack = await MapboxGL.offlineManager.getPack(
        packOptions.name,
      );
      MapboxGL.offlineManager._onProgress(mockOnProgressEvent);
      expect(listener).toHaveBeenCalledWith(
        expectedOfflinePack,
        mockOnProgressEvent.payload,
      );
    });

    it('should call error listener', async () => {
      const listener = jest.fn();
      await MapboxGL.offlineManager.createPack(packOptions, null, listener);
      const expectedOfflinePack = await MapboxGL.offlineManager.getPack(
        packOptions.name,
      );
      MapboxGL.offlineManager._onError(mockErrorEvent);
      expect(listener).toHaveBeenCalledWith(
        expectedOfflinePack,
        mockErrorEvent.payload,
      );
    });

    it('should not call listeners after unsubscribe', async () => {
      const listener = jest.fn();
      await MapboxGL.offlineManager.createPack(packOptions, listener, listener);
      MapboxGL.offlineManager.unsubscribe(packOptions.name);
      MapboxGL.offlineManager._onProgress(mockOnProgressEvent);
      MapboxGL.offlineManager._onError(mockErrorEvent);
      expect(listener).not.toHaveBeenCalled();
    });

    it('should unsubscribe from native events', async () => {
      const noop = () => {};

      await MapboxGL.offlineManager.createPack(packOptions, noop, noop);
      MapboxGL.offlineManager.unsubscribe(packOptions.name);

      expect(
        MapboxGL.offlineManager.subscriptionProgress.remove,
      ).toHaveBeenCalledTimes(1);
      expect(
        MapboxGL.offlineManager.subscriptionError.remove,
      ).toHaveBeenCalledTimes(1);
    });

    it('should unsubscribe event listeners once a pack download has completed', async () => {
      const listener = jest.fn();
      await MapboxGL.offlineManager.createPack(packOptions, listener, listener);

      expect(
        MapboxGL.offlineManager._hasListeners(
          packOptions.name,
          MapboxGL.offlineManager._progressListeners,
        ),
      ).toBeTruthy();

      expect(
        MapboxGL.offlineManager._hasListeners(
          packOptions.name,
          MapboxGL.offlineManager._errorListeners,
        ),
      ).toBeTruthy();

      MapboxGL.offlineManager._onProgress(mockOnProgressCompleteEvent);

      expect(
        MapboxGL.offlineManager._hasListeners(
          packOptions.name,
          MapboxGL.offlineManager._progressListeners,
        ),
      ).toBeFalsy();

      expect(
        MapboxGL.offlineManager._hasListeners(
          packOptions.name,
          MapboxGL.offlineManager._errorListeners,
        ),
      ).toBeFalsy();
    });
  });

  describe('Android', () => {
    beforeEach(() => (Platform.OS = 'android'));

    it('should set pack observer manually', async () => {
      const spy = jest.spyOn(
        NativeModules.RNMBXOfflineModule,
        'setPackObserver',
      );

      const name = `test-${Date.now()}`;
      const noop = () => {};
      const options = { ...packOptions, name };
      await MapboxGL.offlineManager.createPack(options);
      await MapboxGL.offlineManager.subscribe(name, noop, noop);

      expect(spy).toHaveBeenCalled();
      spy.mockRestore();
    });

    it('should not set pack observer manually during create flow', async () => {
      const spy = jest.spyOn(
        NativeModules.RNMBXOfflineModule,
        'setPackObserver',
      );

      const name = `test-${Date.now()}`;
      const noop = () => {};
      const options = { ...packOptions, name };
      await MapboxGL.offlineManager.createPack(options, noop, noop);

      expect(spy).not.toHaveBeenCalled();
      spy.mockRestore();
    });
  });

  describe('iOS', () => {
    beforeEach(() => (Platform.OS = 'ios'));

    it('should not set pack observer manually', async () => {
      const spy = jest.spyOn(
        NativeModules.RNMBXOfflineModule,
        'setPackObserver',
      );

      const name = `test-${Date.now()}`;
      const noop = () => {};
      const options = { ...packOptions, name };
      await MapboxGL.offlineManager.createPack(options);
      await MapboxGL.offlineManager.subscribe(name, noop, noop);

      expect(spy).not.toHaveBeenCalled();
      spy.mockRestore();
    });
  });
});
