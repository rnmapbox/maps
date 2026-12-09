import MapboxMaps

@objc(RNMBXHeatmapLayer)
public class RNMBXHeatmapLayer: RNMBXVectorLayer {
  typealias LayerType = HeatmapLayer

  override func makeLayer(style: Style) throws -> Layer {
    let _ : VectorSource = try self.layerWithSourceID(in: style)
    var layer: Layer = LayerType(id: self.id!, source: self.sourceID!)
    setOptions(&layer)

    return layer
  }

  override func layerType() -> Layer.Type {
    return LayerType.self
  }
  
// @{codepart-replace-start(LayerPropsCommon.codepart-swift.ejs,{layerType:"Heatmap"})}
  func setCommonOptions(_ layer: inout HeatmapLayer) -> Bool {
    var changed = false

    if let sourceLayerID = sourceLayerID {
      layer.sourceLayer = sourceLayerID
      changed = true
    }

    if let sourceID = sourceID {
      if !(existingLayer && sourceID == DEFAULT_SOURCE_ID) && hasSource() {
        layer.source = sourceID
        changed = true
      }
    }

    if let filter = filter, filter.count > 0 {
      do {
        let data = try JSONSerialization.data(withJSONObject: filter, options: .prettyPrinted)
        let decodedExpression = try JSONDecoder().decode(Expression.self, from: data)
        layer.filter = decodedExpression
        hasAppliedFilter = true
        changed = true
      } catch {
        Logger.log(level: .error, message: "parsing filters failed for layer \(optional: id): \(error.localizedDescription)")
      }
    } else if hasAppliedFilter {
      layer.filter = nil
      hasAppliedFilter = false
      changed = true
    }

    return changed
  }

  override func setOptions(_ layer: inout Layer) {
    super.setOptions(&layer)
    if var actualLayer = layer as? LayerType {
      if self.setCommonOptions(&actualLayer) {
        layer = actualLayer
      }
    } else {
      Logger.log(level: .error, message: "Expected layer type to be Heatmap but was \(type(of: layer))")
    }
  }

  override func apply(style : Style) throws {
    try updateStyleLayer(style, type: LayerType.self) { (layer : inout HeatmapLayer) in
      if self.styleLayer != nil {
        self.setOptions(&self.styleLayer!)
      }
      if let styleLayer = self.styleLayer as? LayerType {
        layer = styleLayer
      }
    }
  }
// @{codepart-replace-end}

  override func addStyles() {
    if let style : Style = self.style,
       let reactStyle = reactStyle {
      let styler =  RNMBXStyle(style: style)
      styler.bridge = self.bridge
      
      if var styleLayer = self.styleLayer as? HeatmapLayer {
        styler.heatmapLayer(
          layer: &styleLayer,
          reactStyle: reactStyle,
          oldReactStyle: oldReactStyle,
          applyUpdater: { (updater) in logged("RNMBXHeatmapLayer.updateLayer") {
            try self.updateStyleLayer(style, type: LayerType.self) { (layer: inout HeatmapLayer) in updater(&layer) }
          }},
          isValid: { return self.isAddedToMap() }
        )
        self.styleLayer = styleLayer
      } else {
        fatalError("[xxx] layer is not heatmap layer?!!! \(self.styleLayer)")
      }
    }
  }
  
  func isAddedToMap() -> Bool {
    return true
  }
}
