import AVFoundation
let ds = AVCaptureDevice.DiscoverySession(deviceTypes: [.external, .builtInWideAngleCamera], mediaType: .video, position: .unspecified)
for d in ds.devices where d.localizedName.contains("EMEET") {
  print("DEVICE", d.localizedName, d.modelID)
  for f in d.formats {
    let dim = CMVideoFormatDescriptionGetDimensions(f.formatDescription)
    let sub = CMFormatDescriptionGetMediaSubType(f.formatDescription)
    let s = String(format: "%c%c%c%c", (sub>>24)&255,(sub>>16)&255,(sub>>8)&255,sub&255)
    let r = f.videoSupportedFrameRateRanges.map{"\($0.minFrameRate)-\($0.maxFrameRate)"}.joined(separator:",")
    print(dim.width,"x",dim.height,s,"fps",r)
  }
  print("focus: auto",d.isFocusModeSupported(.continuousAutoFocus),"locked",d.isFocusModeSupported(.locked),"POI",d.isFocusPointOfInterestSupported)
  print("exposure cont",d.isExposureModeSupported(.continuousAutoExposure),"custom",d.isExposureModeSupported(.custom),"locked",d.isExposureModeSupported(.locked))
  print("wb cont",d.isWhiteBalanceModeSupported(.continuousAutoWhiteBalance),"locked",d.isWhiteBalanceModeSupported(.locked))
}
