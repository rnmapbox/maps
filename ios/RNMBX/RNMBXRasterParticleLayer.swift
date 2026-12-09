@_spi(Experimental) import MapboxMaps

@objc(RNMBXRasterParticleLayer)
public class RNMBXRasterParticleLayer: RNMBXLayer {
  typealias LayerType = RasterParticleLayer

  override func makeLayer(style: Style) throws -> Layer {
    var layer = LayerType(id: self.id!, source: sourceID!)
    layer.source = sourceID
    return layer
  }

// @{codepart-replace-start(LayerPropsCommon.codepart-swift.ejs,{layerType:"RasterParticle"})}
  func setCommonOptions(_ layer: inout RasterParticleLayer) -> Bool {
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
      Logger.log(level: .error, message: "Expected layer type to be RasterParticle but was \(type(of: layer))")
    }
  }

  override func apply(style : Style) throws {
    try updateStyleLayer(style, type: LayerType.self) { (layer : inout RasterParticleLayer) in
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
      let styler =  RNMBXStyle(style: self.style!)
      styler.bridge = self.bridge

      if var styleLayer = self.styleLayer as? LayerType {
        styler.rasterParticleLayer(
          layer: &styleLayer,
          reactStyle: reactStyle,
          oldReactStyle: oldReactStyle,
          applyUpdater:{ (updater) in logged("RNMBXRasterParticleLayer.updateLayer") {
            try self.updateStyleLayer(style, type: LayerType.self) { (layer: inout LayerType) in updater(&layer) }
          }},
          isValid: { return self.isAddedToMap() }
        )
        self.styleLayer = styleLayer
      } else {
        fatalError("[xxx] layer is not raster particle layer?!!! \(optional: self.styleLayer)")
      }
    }
  }

  func isAddedToMap() -> Bool {
    return true
  }

  override func layerType() -> Layer.Type {
    return LayerType.self
  }
}
