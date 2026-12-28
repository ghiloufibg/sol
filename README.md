# Sól

A 3D rendering engine written entirely in software, in Java 25, with no GPU and no graphics library. It has two renderers that draw the same scenes:

- a **real-time rasterizer** you can walk through like a game;
- a **physically based path tracer** that renders photorealistic images.

The purpose is to understand 3D graphics by writing every step a graphics card or game engine normally hides. It is not a game engine, and it does not compete with production renderers. Version 1 has static scenes with a moving camera.

## Modules

| Module | Contents | Depends on |
|---|---|---|
| `sol-core` | Shared types, image buffers, exceptions, configuration | – |
| `sol-math` | Vectors, matrices, quaternions, rays, boxes, sampling | core |
| `sol-scene` | Scene graph, meshes, materials, lights, cameras | math |
| `sol-assets` | OBJ, glTF, JSON, textures, HDR images; image comparison harness as a test-jar | scene |
| `sol-raster` | Rasterization pipeline | scene |
| `sol-trace` | BVH, intersection, integrator | scene |
| `sol-viewer` | Swing window, camera controls, frame statistics | raster, trace, assets |
| `sol-game` | First-person demo | viewer |
| `sol-cli` | Headless rendering to a file | raster, trace, assets |
| `sol-bench` | JMH benchmarks, standard scenes | raster, trace, assets |

The two renderers never depend on each other.

## Milestones

Each milestone ends with something to look at or run, and is finished only when all its "Done when" items hold. ✍️ marks the pieces written by hand.

| | Milestone | Result | Needs | Phase | Status |
|---|---|---|---|---|---|
| M0 | Build and guardrails | Green `mvn verify` on an empty skeleton | – | 1 | Done |
| M1 | Maths and image harness | Images can be compared automatically | M0 | 1 | Done |
| M2 | First picture | Wireframe of an OBJ model | M1 | 1 | Done |
| M3 | Solid triangles | Correctly occluded model, no gaps | M2 | 2 | Done |
| M4 | Textured world | Fly through a textured scene | M3 | 2 | Done |
| M5 | Light and shadow | Lit scene with soft shadows | M4 | 3 | Done |
| M6 | glTF | Khronos sample models on screen | M5 | 3 | Done |
| M7 | Parallel and SIMD | Same images, much faster | M5 | 3 | Done |
| M8 | The game | **Part 1 accepted:** playable demo | M6, M7 | 3 | Done |
| M9 | Rays and BVH | Ray-cast view of a large mesh | M2 | 4 | Done |
| M10 | Global illumination | Cornell box converging to Mitsuba | M9 | 4 | To do |
| M11 | Materials and noise | **Part 2 accepted:** metal, glass, MIS | M6, M10 | 5 | To do |
| M12 | Performance and release | Published benchmarks, v1.0 | M8, M11 | 6 | To do |

M9 needs only M2, so the path tracer can start before the game is finished. Phase 3 is the heaviest part of the original plan (one week for M5 to M8). If time runs short, M9 and M10 can go ahead of M7 and M8.

### M0: Build and guardrails

- Multi-module Maven build on Java 25, with `jdk.incubator.vector` enabled for compiling, testing and running.
- Google Java Format, Checkstyle `MethodName` rule for `@Test` methods, enforcer rule banning runtime dependencies.
- `pre-commit` hook running `mvn verify`; `commit-msg` extended to check Conventional Commits and the 3-line limit.
- CI running the same `mvn verify`, plus the commit rules on every pushed commit.
- `sol-core` exceptions and logging configuration.

**Done when**
- `mvn verify` passes from a fresh clone, locally and in CI.
- Badly formatted code, a camelCase test name, a runtime dependency and an invalid commit message are each shown to be rejected.

### M1: Maths and image harness

- Vectors, 4×4 matrices, quaternions, rays, bounding boxes.
- Conventions fixed once: right-handed, Y up, camera looking down −Z, counter-clockwise front faces, column vectors (as in glTF).
- Linear float image and packed sRGB image, PNG input and output, lossless float PFM input and output.
- ✍️ Image comparison harness: golden-image comparison with a visual diff on failure, and error measurement (RMSE) on linear images.

**Done when**
- Property tests pass: a matrix times its inverse gives the identity, rotations preserve length, and singular matrices and NaN are handled explicitly.
- The harness detects a one-pixel change, writes a diff image, and reports mismatched sizes clearly.

### M2: First picture

- Immutable scene model: scene graph, meshes, materials, lights, cameras.
- OBJ and MTL loader, `sol-cli` rendering to PNG, script downloading the test models.
- Camera and projection transforms, near-plane line clipping, wireframe drawing.

**Done when**
- `sol-cli` turns an OBJ file into a recognisable wireframe PNG, protected by a golden image.
- Malformed OBJ files, missing materials and degenerate triangles give a `SolAssetException` naming the file and line, or a documented fallback.

### M3: Solid triangles

- Near-plane clipping in homogeneous coordinates, frustum and back-face culling.
- ✍️ Edge-function rasterization with the top-left fill rule, on fixed-point sub-pixel coordinates so that edge tests are exact.
- Depth buffer and perspective-correct interpolation.

**Done when**
- Fill-rule tests pass: a mesh of adjacent triangles covers every pixel exactly once, including shared edges through pixel centres.
- A camera inside an object, or a triangle crossing the near plane, renders without artefacts or exceptions.
- Golden images cover intersecting triangles and a perspective checkerboard.

### M4: Textured world

- Texture loading, sRGB to linear conversion, bilinear filtering, mipmaps.
- Swing viewer writing directly into the `BufferedImage` pixel array, free-flying camera, frame rate and frame time display.

**Done when**
- A textured scene can be explored in the viewer, and a receding floor does not shimmer or bend.
- Golden images cover each mipmap level and the texture wrap modes; a missing texture is reported clearly.
- Rendering a frame allocates nothing per pixel or triangle.

### M5: Light and shadow

- Blinn–Phong shading in linear light, directional and point lights.
- Normal maps with tangent space.
- Shadow maps with percentage-closer filtering for directional lights; point lights cast no shadows in v1.

**Done when**
- Golden images cover each light type, a normal-mapped surface and a soft shadow.
- The shadow scene shows neither acne nor visibly detached shadows.

### M6: glTF

- Hand-written JSON reader, with its own tests for malformed input, escapes, numbers and nesting depth.
- glTF 2.0 in `.gltf` and `.glb`: buffers, accessors, node hierarchy, textures, cameras, metallic-roughness materials.
- One documented mapping from glTF materials to Sól's materials, for both renderers.

**Done when**
- A chosen list of Khronos sample models loads and matches golden images.
- Truncated buffers, out-of-range accessors and unsupported required extensions each give a clear `SolAssetException`.

### M7: Parallel and SIMD

- Triangles binned into screen tiles, rendered on a fixed platform-thread pool.
- Vector API shading of several pixels at once, keeping the scalar path as the reference.
- Benchmarks recorded before and after each step.

**Done when**
- Images are identical on 1 thread and on all threads, and in scalar and vector mode.
- JMH shows the gain of each step on a standard scene. An optimisation that gains nothing is removed.

### M8: The game

- First-person camera with mouse look and keyboard movement.
- Collisions against the level, with sliding along walls.
- Level loaded from glTF, objects to collect, timer, win screen, frame statistics.

**Done when**
- The game can be played from start to finish, and the player cannot pass through walls, even at a low frame rate.
- Median and 99th-percentile frame times are measured on a named machine. Target: 60 frames per second at 640×480.

### M9: Rays and BVH

- Möller–Trumbore intersection, camera ray generation, robust offsets against self-intersection.
- BVH built with the surface area heuristic, stored in flat primitive arrays.
- Brute-force intersector kept as the test reference.

**Done when**
- For random rays, BVH and brute force return the same hit. Equal distances are resolved by the lowest triangle index, so the comparison is exact.
- Empty scenes, zero-area and NaN triangles, and many coincident centroids are handled.
- A normals view of a mesh with at least 100,000 triangles renders, with a measured speed-up over brute force.

### M10: Global illumination

- ✍️ Path tracing integrator loop, with Russian roulette.
- Diffuse and emissive materials, cosine-weighted sampling.
- Random sequence seeded per pixel and sample; each pixel accumulated by a single thread, in sample order.
- Progressive rendering in the viewer, with basic exposure and sRGB conversion.
- Script producing the Mitsuba 3 reference with an identical scene description.

**Done when**
- The Cornell box error against Mitsuba, in linear colour, shrinks at roughly 1/√N as samples double, with no plateau from bias.
- The white furnace test passes for a diffuse object.
- The same settings give an identical image on 1 thread and on all threads.

### M11: Materials and noise

- GGX metal with visible-normal sampling, and energy compensation for rough surfaces.
- Glass with refraction, Fresnel reflection and total internal reflection.
- Next event estimation, then multiple importance sampling.
- Depth of field, tone mapping, Radiance `.hdr` output.

**Done when**
- The white furnace test passes for every material. GGX is checked across the roughness range, within a stated tolerance.
- Sampling densities integrate to 1, and sampled directions match them statistically.
- Every sampling strategy converges to the same image, and MIS gives a lower error at equal samples on a scene with small and large lights and varied roughness.
- Metal and glass scenes converge toward their Mitsuba references.
- The same glTF scene renders in both renderers.

### M12: Performance and release

- Profiling of both renderers, removal of remaining allocations.
- Vector API tests of one ray against several boxes, with a wide BVH if measurements justify it.
- README with images, usage instructions and benchmarks.

**Done when**
- Frames per second and rays per second are published for standard scenes, with machine, JVM and command to reproduce them.
- Optimised code still passes every golden, reference and determinism test.
- A fresh clone can be built and both renderers run by following the README alone.

### After v1

Independent of each other: denoiser, image-based lighting, skeletal animation, game physics, Vulkan backend through FFM.

## Measurements

Intel Xeon at 2.10 GHz, 4 virtual processors, AVX-512, OpenJDK 25.0.1. The machine is shared, hence the wide intervals.

Rasterizer at 640×480, in frames per second (`scripts/bench.sh Rasterizer -f 3 -wi 5 -w 1 -i 10 -r 1`):

| Scene | Threads | Scalar | Vector API | Gain |
|---|---|---|---|---|
| `spheres`: 216,012 small triangles | 1 | 17.3 ± 1.5 | 25.8 ± 1.3 | ×1.5 |
| `spheres` | 4 | 76.8 ± 1.4 | 102.7 ± 6.5 | ×1.3 |
| `hall`: large textured triangles | 1 | 9.3 ± 0.5 | 21.4 ± 0.5 | ×2.3 |
| `hall` | 4 | 37.6 ± 0.4 | 80.2 ± 1.6 | ×2.1 |

The game at 640×480 on 4 threads (`scripts/sol.sh game --measure`): median frame 8.3 ms, 99th percentile 11.5 ms.

Finding the closest triangle among 216,012, on one thread, in rays per second (`scripts/bench.sh Intersection`):

| Rays | Every triangle | BVH | Gain |
|---|---|---|---|
| From the camera | 446 ± 316 | 806,000 ± 75,000 | about ×1800 |
| Random, like indirect light | 514 ± 40 | 559,000 ± 234,000 | about ×1100 |

## Design decisions

- **Reproducible arithmetic.** Golden images must match on every machine. Pixel code uses `StrictMath` or its own approximations for transcendental functions, and scalar and vector paths make the same choice about fused multiply-add. Vector reductions with unspecified ordering are not used on floats.
- **Fast and slow tests.** The pre-commit hook runs the full `mvn verify`, so that build contains only fast tests. Convergence tests against Mitsuba run in a separate Maven profile, which fails if the references are missing instead of skipping silently.
- **Energy compensation for GGX.** The standard single-scattering model loses energy on rough surfaces, so it cannot pass a strict white furnace test without this correction.
- **Test models.** The Stanford repository distributes PLY files, which Sól does not read, so the download script fetches versions already converted to OBJ, along with the Khronos samples.
