import { useState } from 'react';
import { Button, StyleSheet, Text, View } from 'react-native';
import { Camera, MapView, PointAnnotation } from '@rnmapbox/maps';

import Bubble from '../common/Bubble';
import { type ExampleWithMetadata } from '../common/ExampleMetadata'; // exclude-from-doc

const CENTER: [number, number] = [-73.9857, 40.7462];
const OPACITIES = [1, 0.6, 0.2];
const SIZES = [1, 1.5, 0.5];

const styles = StyleSheet.create({
  matchParent: { flex: 1 },
  label: {
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 8,
    borderWidth: 1,
    borderColor: '#333',
    backgroundColor: '#36c',
  },
  labelText: { fontWeight: 'bold', color: 'white' },
});

const PointAnnotationOpacityAndSize = () => {
  const [opacityIndex, setOpacityIndex] = useState(0);
  const [sizeIndex, setSizeIndex] = useState(0);
  const iconOpacity = OPACITIES[opacityIndex];
  const iconSize = SIZES[sizeIndex];

  return (
    <>
      <Button
        title={`iconOpacity: ${iconOpacity}`}
        onPress={() => setOpacityIndex((prev) => (prev + 1) % OPACITIES.length)}
      />
      <Button
        title={`iconSize: ${iconSize}`}
        onPress={() => setSizeIndex((prev) => (prev + 1) % SIZES.length)}
      />
      <MapView style={styles.matchParent}>
        <Camera defaultSettings={{ centerCoordinate: CENTER, zoomLevel: 17 }} />
        <PointAnnotation
          id="opacity-and-size"
          coordinate={CENTER}
          // The bottom center of the label stays on the coordinate as it
          // scales
          anchor={{ x: 0.5, y: 1 }}
          iconOpacity={iconOpacity}
          iconSize={iconSize}
        >
          <View style={styles.label}>
            <Text style={styles.labelText}>Point annotation</Text>
          </View>
        </PointAnnotation>
      </MapView>
      <Bubble>
        <Text>
          Tap the buttons to change the annotation's opacity and size.
        </Text>
      </Bubble>
    </>
  );
};

export default PointAnnotationOpacityAndSize;

/* end-example-doc */

const metadata: ExampleWithMetadata['metadata'] = {
  title: 'Point Annotation Opacity and Size',
  tags: [
    'PointAnnotation',
    'PointAnnotation#iconOpacity',
    'PointAnnotation#iconSize',
  ],
  docs: `
Changes a point annotation's \`iconOpacity\` and \`iconSize\`. The annotation scales around its \`anchor\`.
`,
};
PointAnnotationOpacityAndSize.metadata = metadata;
