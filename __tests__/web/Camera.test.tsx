import * as React from 'react';
import TestRenderer, { act } from 'react-test-renderer';

import { type CameraRef } from '../../src/components/Camera';
import Camera from '../../src/web/components/Camera';
import MapContext from '../../src/web/MapContext';

const map = {
  easeTo: jest.fn(),
  flyTo: jest.fn(),
  jumpTo: jest.fn(),
  once: jest.fn(),
  setMaxBounds: jest.fn(),
  setMaxZoom: jest.fn(),
  setMinZoom: jest.fn(),
};

function renderCamera(props: React.ComponentProps<typeof Camera> = {}) {
  const ref = React.createRef<CameraRef>();
  act(() => {
    TestRenderer.create(
      <MapContext.Provider value={{ map: map as unknown as mapboxgl.Map }}>
        <Camera ref={ref} {...props} />
      </MapContext.Provider>,
    );
  });
  return ref.current!;
}

describe('web Camera animationEasing', () => {
  beforeEach(() => {
    jest.clearAllMocks();
  });

  test.each([
    ['linear', 0.5],
    ['easeIn', 0.2425],
    ['easeOut', 0.7575],
    ['easeInOut', 0.5],
  ] as const)('setCamera flies with the %s curve', (animationEasing, mid) => {
    renderCamera().setCamera({
      zoomLevel: 5,
      animationMode: 'flyTo',
      animationEasing,
    });

    const { easing } = map.flyTo.mock.calls[0][0];
    expect(easing(0)).toBeCloseTo(0);
    expect(easing(0.5)).toBeCloseTo(mid, 3);
    expect(easing(1)).toBeCloseTo(1);
  });

  test('passes the easing from props', () => {
    renderCamera({
      zoomLevel: 5,
      animationMode: 'flyTo',
      animationEasing: 'easeIn',
    });

    expect(map.flyTo).toHaveBeenCalledWith(
      expect.objectContaining({ easing: expect.any(Function) }),
    );
  });

  test('keeps the mapbox-gl default when unset', () => {
    renderCamera().setCamera({ zoomLevel: 5, animationMode: 'flyTo' });

    expect(map.flyTo.mock.calls[0][0]).not.toHaveProperty('easing');
  });

  test('does not affect easeTo', () => {
    renderCamera().setCamera({
      zoomLevel: 5,
      animationMode: 'easeTo',
      animationEasing: 'easeIn',
    });

    expect(map.easeTo.mock.calls[0][0]).not.toHaveProperty('easing');
  });
});
