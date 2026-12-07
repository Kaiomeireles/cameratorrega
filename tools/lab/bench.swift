// Mede fps real e intervalo entre quadros por resolucao, usando presets de sessao (macOS ignora activeFormat
// quando ha preset). Uso: bench <segundos> 720|1080|4k ...
import AVFoundation

final class Bench: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate {
  var times: [Double] = []; var dims = ""
  func captureOutput(_ o: AVCaptureOutput, didOutput sb: CMSampleBuffer, from c: AVCaptureConnection) {
    times.append(CMSampleBufferGetPresentationTimeStamp(sb).seconds)
    if dims.isEmpty, let px = CMSampleBufferGetImageBuffer(sb) { dims = "\(CVPixelBufferGetWidth(px))x\(CVPixelBufferGetHeight(px))" }
  }
}
let a = CommandLine.arguments, secs = Double(a[1])!
let ds = AVCaptureDevice.DiscoverySession(deviceTypes: [.external], mediaType: .video, position: .unspecified)
guard let dev = ds.devices.first(where: { $0.localizedName.contains("EMEET") }) else { print("EMEET nao encontrada"); exit(2) }
let sem = DispatchSemaphore(value: 0); var ok = false
AVCaptureDevice.requestAccess(for: .video) { ok = $0; sem.signal() }; sem.wait()
guard ok else { print("sem permissao"); exit(3) }
let presets: [String: AVCaptureSession.Preset] = ["720": .hd1280x720, "1080": .hd1920x1080, "4k": .hd4K3840x2160, "vga": .vga640x480]
for name in a.dropFirst(2) {
  guard let preset = presets[name] else { continue }
  let s = AVCaptureSession(); s.beginConfiguration()
  guard s.canSetSessionPreset(preset) else { print("\(name): preset indisponivel"); continue }
  s.sessionPreset = preset; s.addInput(try AVCaptureDeviceInput(device: dev))
  let out = AVCaptureVideoDataOutput(); let b = Bench(); out.alwaysDiscardsLateVideoFrames = true
  out.setSampleBufferDelegate(b, queue: DispatchQueue(label: "b")); s.addOutput(out); s.commitConfiguration()
  s.startRunning(); Thread.sleep(forTimeInterval: 1.5); b.times.removeAll(); Thread.sleep(forTimeInterval: secs); s.stopRunning()
  let t = b.times; guard t.count > 3 else { print("\(name): sem quadros"); continue }
  let d = zip(t.dropFirst(), t).map { $0 - $1 }; let mean = d.reduce(0, +) / Double(d.count)
  let sd = (d.map { ($0 - mean) * ($0 - mean) }.reduce(0, +) / Double(d.count)).squareRoot()
  let fr = dev.activeFormat.videoSupportedFrameRateRanges.map { "\($0.maxFrameRate)" }.joined(separator: "/")
  print(String(format: "preset %@ -> recebido %@: %.1f fps, intervalo %.1f ms (desvio %.1f, max %.1f), %d quadros; faixas do formato ativo: %@", name, b.dims, 1 / mean, mean * 1000, sd * 1000, d.max()! * 1000, t.count, fr))
  Thread.sleep(forTimeInterval: 0.5)
}
