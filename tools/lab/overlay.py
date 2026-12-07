"""Desenha todos os pontos do Apple Vision sobre o quadro real. Uso: overlay.py <img> <json> <saida> [recorte x0 y0 x1 y1]"""
import json, sys
import cv2

img = cv2.imread(sys.argv[1]); d = json.load(open(sys.argv[2])); f = d["faces"][0]
x, y, w, h = [int(v) for v in f["box"]]
cv2.rectangle(img, (x, y), (x + w, y + h), (255, 200, 0), 2)
groups = {"faceContour": (0, 255, 255), "leftEye": (0, 255, 0), "rightEye": (0, 255, 0), "noseCrest": (255, 0, 255)}
for key, col in groups.items():
    pts = [(int(a), int(b)) for a, b in f[key]]
    for i, p in enumerate(pts):
        cv2.circle(img, p, 4, col, -1)
        if i: cv2.line(img, pts[i - 1], p, col, 1)
for key in ("leftPupil", "rightPupil"):
    for a, b in f[key]:
        cv2.drawMarker(img, (int(a), int(b)), (0, 0, 255), cv2.MARKER_CROSS, 40, 2)
        cv2.circle(img, (int(a), int(b)), 5, (0, 0, 255), -1)
lp, rp = f["leftPupil"][0], f["rightPupil"][0]
cv2.line(img, (int(lp[0]), int(lp[1])), (int(rp[0]), int(rp[1])), (0, 165, 255), 2)
dist = ((lp[0] - rp[0]) ** 2 + (lp[1] - rp[1]) ** 2) ** 0.5
cv2.putText(img, f"DP = {dist:.1f} px (sem calibracao: nao e mm)", (x - 80, y - 14), cv2.FONT_HERSHEY_SIMPLEX, 0.9, (0, 165, 255), 2)
if len(sys.argv) > 8:
    x0, y0, x1, y1 = [int(v) for v in sys.argv[5:9]]
    img = cv2.resize(img[y0:y1, x0:x1], None, fx=2, fy=2, interpolation=cv2.INTER_CUBIC)
cv2.imwrite(sys.argv[3], img)
