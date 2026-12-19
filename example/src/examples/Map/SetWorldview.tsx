import { useEffect, useState } from 'react';
import { ButtonGroup } from '@rneui/base';
import Mapbox, { Camera, MapView } from '@rnmapbox/maps';

import { type ExampleWithMetadata } from '../common/ExampleMetadata'; // exclude-from-doc

const CENTER_COORD = [77.5, 34.5];

const WORLDVIEWS = [
  { label: 'Default', code: null },
  { label: 'US', code: 'US' },
  { label: 'IN', code: 'IN' },
  { label: 'CN', code: 'CN' },
];

const SetWorldview = () => {
  const [selected, setSelected] = useState(0);

  useEffect(() => {
    Mapbox.setWorldview(WORLDVIEWS[selected]?.code ?? null);
  }, [selected]);

  // The worldview is app-wide and persisted, so don't leave it set for other screens
  useEffect(
    () => () => {
      Mapbox.setWorldview(null);
    },
    [],
  );

  return (
    <>
      <ButtonGroup
        buttons={WORLDVIEWS.map(({ label }) => label)}
        selectedIndex={selected}
        onPress={setSelected}
      />
      <MapView
        key={selected}
        style={{ flex: 1 }}
        styleURL="mapbox://styles/mapbox/standard"
      >
        <Camera
          defaultSettings={{ centerCoordinate: CENTER_COORD, zoomLevel: 4 }}
        />
      </MapView>
    </>
  );
};

export default SetWorldview;

/* end-example-doc */

const metadata: ExampleWithMetadata['metadata'] = {
  title: 'Set Worldview',
  tags: ['Mapbox#setWorldview'],
  docs: `
Sets the worldview of all maps in the app with \`Mapbox.setWorldview\`, which changes how disputed boundaries and their labels are drawn.
`,
  webSupported: true,
};
SetWorldview.metadata = metadata;
