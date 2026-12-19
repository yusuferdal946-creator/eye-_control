# Third-party notices

## MediaPipe Face Landmarker model

The application build downloads the unmodified Google MediaPipe Face Landmarker float16 model bundle:

- Upstream: https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task
- Model documentation: https://developers.google.com/edge/mediapipe/solutions/vision/face_landmarker
- SHA-256: `64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff`
- Copyright: Google LLC / MediaPipe Authors
- License: Apache License 2.0

The model is included in the generated APK after the build task downloads and verifies it. The app does not download the model or send camera frames over the network while running.