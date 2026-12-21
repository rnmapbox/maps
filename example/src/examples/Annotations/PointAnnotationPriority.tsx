import { useState } from 'react';
import { Button, StyleSheet, Text, View } from 'react-native';
import { Camera, MapView, PointAnnotation } from '@rnmapbox/maps';

import Bubble from '../common/Bubble';
import { type ExampleWithMetadata } from '../common/ExampleMetadata'; // exclude-from-doc

const CENTER: [number, number] = [-73.9857, 40.7462];
const ANNOTATIONS = [
  { name: 'Red', color: '#d33' },
  { name: 'Blue', color: '#36c' },
  { name: 'Green', color: '#393' },
];

const styles = StyleSheet.create({
  matchParent: { flex: 1 },
  label: {
    width: 120,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 8,
    borderWidth: 1,
    borderColor: '#333',
  },
  labelText: { fontWeight: 'bold', color: 'white' },
});

const PointAnnotationPriority = () => {
  const [topIndex, setTopIndex] = useState(0);

  return (
    <>
      <Button
        title="Bring the next annotation to the top"
        onPress={() => setTopIndex((prev) => (prev + 1) % ANNOTATIONS.length)}
      />
      <MapView style={styles.matchParent}>
        <Camera defaultSettings={{ centerCoordinate: CENTER, zoomLevel: 17 }} />
        {ANNOTATIONS.map(({ name, color }, i) => (
          <PointAnnotation
            key={name}
            id={`priority-${i}`}
            // Offset each annotation a little, so they overlap
            coordinate={[CENTER[0] + i * 0.0002, CENTER[1] - i * 0.0001]}
            priority={i === topIndex ? 1 : 0}
          >
            <View style={[styles.label, { backgroundColor: color }]}>
              <Text style={styles.labelText}>{name}</Text>
            </View>
          </PointAnnotation>
        ))}
      </MapView>
      <Bubble>
        <Text>
          On top: {ANNOTATIONS[topIndex]?.name}, which has priority 1. The
          others have priority 0.
        </Text>
      </Bubble>
    </>
  );
};

export default PointAnnotationPriority;

/* end-example-doc */

const metadata: ExampleWithMetadata['metadata'] = {
  title: 'Point Annotation Priority',
  tags: ['PointAnnotation', 'PointAnnotation#priority'],
  docs: `
Three overlapping point annotations. The button changes which one has the higher \`priority\`, so it's drawn on top.
`,
};
PointAnnotationPriority.metadata = metadata;
