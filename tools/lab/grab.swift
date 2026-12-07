// Captura N quadros da EMEET (ou outra camera) via AVFoundation e grava PNGs. Uso: grab <720|1080|4k> <n> <pasta>
import AVFoundation
import AppKit

final class Grabber: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate {
  var n = 0, max = 1, dir = "", skip = 15
  let done = DispatchSemaphore(value: 0)
  func captureOutput(_ o: AVCaptureOutput, didOutput sb: CMSampleBuffer, from c: AVCaptureConnection) {
    if skip > 0 { skip -= 1; return }  // descarta quadros iniciais (auto exposicao/foco)
    guard n < max, let px = CMSampleBufferGetImageBuffer(sb) else { return }
    let img = CIImage(cvPixelBuffer: px)
    let rep = NSBitmapImageRep(ciImage: img)
    try? rep.representation(using: .png, properties: [:])?.write(to: URL(fileURLWithPath: "\(dir)/frame_\(n).png"))
    n += 1
    if n == max { done.signal() }
  }
}
let a = CommandLine.arguments
let preset: AVCaptureSession.Preset = ["720": .hd1280x720, "1080": .hd1920x1080, "4k": .hd4K3840x2160][a[1]] ?? .hd1920x1080
let count = Int(a[2])!, dir = a[3]
try? FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
let ds = AVCaptureDevice.DiscoverySession(deviceTypes: [.external], mediaType: .video, position: .unspecified)
guard let dev = ds.devices.first(where: { $0.localizedName.contains("EMEET") }) else { print("EMEET nao encontrada"); exit(2) }
let sem = DispatchSemaphore(value: 0); var ok = false
AVCaptureDevice.requestAccess(for: .video) { ok = $0; sem.signal() }; sem.wait()
guard ok else { print("sem permissao de camera para este terminal"); exit(3) }
let s = AVCaptureSession(); s.beginConfiguration(); s.sessionPreset = preset  // macOS ignora activeFormat quando ha preset
s.addInput(try AVCaptureDeviceInput(device: dev))
let out = AVCaptureVideoDataOutput(); let g = Grabber(); g.max = count; g.dir = dir
out.setSampleBufferDelegate(g, queue: DispatchQueue(label: "grab")); s.addOutput(out); s.commitConfiguration()
s.startRunning()
if g.done.wait(timeout: .now() + 20) == .timedOut { print("timeout sem quadros"); exit(5) }
s.stopRunning(); print("ok \(count) quadros (preset \(a[1])) em \(dir)")
