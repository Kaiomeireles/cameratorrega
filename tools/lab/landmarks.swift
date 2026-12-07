// Landmarks faciais via Apple Vision (SO LABORATORIO no Mac; producao usa MediaPipe no Android).
// Uso: landmarks <imagem.png>  -> JSON em px da imagem original (origem no canto superior esquerdo).
import Vision
import AppKit

let path = CommandLine.arguments[1]
guard let img = NSImage(contentsOfFile: path), let cg = img.cgImage(forProposedRect: nil, context: nil, hints: nil) else { print("{\"error\":\"imagem\"}"); exit(1) }
let W = Double(cg.width), H = Double(cg.height)
let req = VNDetectFaceLandmarksRequest()
req.constellation = .constellation76Points
try VNImageRequestHandler(cgImage: cg).perform([req])
func pts(_ r: VNFaceLandmarkRegion2D?, _ box: CGRect) -> [[Double]] {
  guard let r = r else { return [] }
  return r.normalizedPoints.map { p in [(Double(box.minX) + Double(p.x) * Double(box.width)) * W, (1 - (Double(box.minY) + Double(p.y) * Double(box.height))) * H] }
}
var faces: [[String: Any]] = []
for f in req.results ?? [] {
  let b = f.boundingBox, l = f.landmarks
  faces.append([
    "box": [Double(b.minX) * W, (1 - Double(b.maxY)) * H, Double(b.width) * W, Double(b.height) * H],
    "yaw": f.yaw?.doubleValue ?? NSNull(), "pitch": f.pitch?.doubleValue ?? NSNull(), "roll": f.roll?.doubleValue ?? NSNull(),
    "leftPupil": pts(l?.leftPupil, b), "rightPupil": pts(l?.rightPupil, b),
    "leftEye": pts(l?.leftEye, b), "rightEye": pts(l?.rightEye, b), "noseCrest": pts(l?.noseCrest, b), "faceContour": pts(l?.faceContour, b),
  ])
}
let d = try JSONSerialization.data(withJSONObject: ["width": W, "height": H, "faces": faces], options: [])
print(String(data: d, encoding: .utf8)!)
