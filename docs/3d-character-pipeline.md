# 3D character pipeline

## Runtime

- Android renderer: SceneView 4.18.0, backed by Google Filament.
- License: Apache-2.0.
- Model interchange: glTF 2.0 binary (.glb).
- Runtime component: Agent3DScene.kt.
- The renderer and model playback stay on-device; no paid 3D service or per-frame cloud request is required.

## Character asset contract

Each production character GLB should contain:

- A skinned humanoid mesh and armature.
- Named animation clips: Idle, Listening, Thinking, Speaking.
- Facial morph targets (blend shapes) for blinking, jaw movement, smiles, brows and eye direction.
- Morph-target animation tracks in the clips, not just static shape keys.
- PBR textures sized for mobile. Prefer 1K/2K textures and a moderate polygon budget.

SceneView/Filament supports glTF skin/joint animation and morph-target animation. The Android viewport selects a named clip from the current agent state. Real phoneme-level lip sync is a separate stage: it needs viseme/timing data from speech synthesis rather than a generic looping mouth animation.

## Free asset candidate reviewed

Repository: https://github.com/s0ck3t/VideoIntoBlenderModel

The repository's code is Apache-2.0. Its asset register lists assets/rigs/attractor_mechanic_tpose.fbx as CC0-1.0 and describes it as a stylized humanoid rig with 61 bones and 52 ARKit facial blend shapes. Only this explicitly CC0 asset is a candidate for adaptation. Other bundled models have separate licences and must not be assumed to share the CC0 terms.

The source FBX has not yet been copied into this app. It must be converted and inspected in Blender 4.2+ before it is shipped. The exported GLB must be checked for skin joints, morph-target names, animation clips, texture size and file size.

## Planned state mapping

| App state | GLB animation |
| --- | --- |
| Ready / idle | Idle |
| Voice input active | Listening |
| Task processing | Thinking |
| TTS playback | Speaking |

## Mobile performance rules

- Load the focused agent first; do not instantiate all eight full character scenes at once.
- Reuse the same base mesh where practical and vary materials/accessories for agent identity.
- Keep textures and mesh complexity appropriate for mid-range Android devices.
- Keep a graceful non-3D fallback until a valid GLB has loaded.
- Verify both APK size and runtime memory before enabling the 3D scene across the whole carousel.