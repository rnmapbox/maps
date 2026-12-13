import { useRef, useState } from 'react';
import { Button, Text } from 'react-native';
import { MapView, Camera } from '@rnmapbox/maps';

import Bubble from '../common/Bubble';

const QueryFeaturesetFeatures = () => {
  const map = useRef<MapView>(null);
  const [labels, setLabels] = useState<string[]>([]);

  const listPlaceLabels = async () => {
    const result = await map.current?.queryRenderedFeaturesetFeatures(
      'place-labels',
      'basemap',
    );
    const names = (result?.features ?? []).map(
      (feature) => `${feature.properties?.name} (${feature.properties?.class})`,
    );
    setLabels(names);
  };

  return (
    <>
      <MapView
        ref={map}
        style={styles.mapView}
        styleURL={'mapbox://styles/mapbox/standard'}
      >
        <Camera
          defaultSettings={{
            centerCoordinate: [-74.00597, 40.71427],
            zoomLevel: 11,
          }}
        />
      </MapView>
      <Bubble>
        <Button title="List place labels" onPress={listPlaceLabels} />
        <Text testID="place-labels">{labels.slice(0, 8).join('\n')}</Text>
      </Bubble>
    </>
  );
};

const styles = {
  mapView: { flex: 1 },
};

/* end-example-doc */

/** @type ExampleWithMetadata['metadata'] */
const metadata = {
  title: 'Query Featureset Features',
  tags: ['MapView#queryRenderedFeaturesetFeatures', 'StyleImport', 'v11'],
  docs: `
# Query Featureset Features

Lists the place labels the map shows, from the \`place-labels\` featureset of the Mapbox Standard style.
The labels are in the \`basemap\` style import, so \`queryRenderedFeaturesInRect\` can't find them.
`,
  excludeFromPercy: true,
};

QueryFeaturesetFeatures.metadata = metadata;

export default QueryFeaturesetFeatures;
