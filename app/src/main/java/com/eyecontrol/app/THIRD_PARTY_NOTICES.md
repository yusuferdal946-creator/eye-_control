# Third-party notices

## MediaPipe Face Landmarker model

The application build downloads the unmodified Google MediaPipe Face Landmarker float16 model bundle:

- Upstream: https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task
- Model documentation: https://developers.google.com/edge/mediapipe/solutions/vision/face_landmarker
- SHA-256: `64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff`
- Copyright: Google LLC / MediaPipe Authors
- License: Apache License 2.0

The model is included in the generated APK after the build task downloads and verifies it. The app does not download the model or send camera frames over the network while running.

## Gaze Control algorithm reference

- Project: https://github.com/Deep-SkyLabs/gaze-control
- License file in the inspected repository revision: MIT License
- Copyright: Copyright (c) 2025 Deep Skylabs
- Adaptation: EYE CONTROL 0.7.0 adds an independently implemented, confidence-aware One Euro gaze filter based on the published filtering approach used by the upstream project. No upstream ONNX model weights or service code are bundled.
- The MIT notice is reproduced here to preserve attribution for the algorithm reference.

MIT License

Copyright (c) 2025 [Deep Skylabs]

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
