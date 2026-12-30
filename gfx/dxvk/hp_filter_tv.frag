#version 450
// An old television, in one pass over the finished picture. Our own work, under the licence of this repository (MIT);
// what goes in and the gamma ramp are as in DXVK's dxvk_present_frag_blit.frag (zlib licence, https://github.com/doitsujin/dxvk).
//
// Lines and mask only move light from one row or column to the next: over one line, and over one triad of the mask, the factors
// add up to none, so the picture keeps its light and an even area stays even. Both have whole numbers of pixels of the screen.
// What is bright gets less of both, as on a tube, and so nothing is cut off at white and letters stay solid.

layout(constant_id = 1) const bool s_gamma_bound = true;

layout(binding = 0) uniform sampler2D s_image;    // (its coordinates are pixels)
layout(binding = 1) uniform sampler1D s_gamma;

layout(location = 0) in  vec2 i_coord;
layout(location = 0) out vec4 o_color;

const float LINES = 360.0;     // the rows of the games' maps; a battle has 216 or 360
const float BLUR  = 0.25;      // to each side, in pixels
const float LINE  = 0.5;       // how much light the dark row of a line gives away
const float MASK  = 0.08;

void main() {
  vec2 size = vec2(textureSize(s_image, 0));
  vec2 at = i_coord * size;
  vec2 left = clamp(at - vec2(BLUR, 0.0), vec2(0.5), size - 0.5), right = clamp(at + vec2(BLUR, 0.0), vec2(0.5), size - 0.5);
  vec4 color = 0.5 * (textureLod(s_image, left, 0.0) + textureLod(s_image, right, 0.0));

  if (s_gamma_bound) {
    color = vec4(
      texture(s_gamma, color.r).r,
      texture(s_gamma, color.g).g,
      texture(s_gamma, color.b).b,
      color.a);
  }

  vec3 light = color.rgb * color.rgb;
  float most = max(light.r, max(light.g, light.b)), room = 1.0 - most * most;

  float high = max(2.0, round(1.0 / (abs(dFdy(i_coord.y)) * LINES)));
  float row = mod(floor(gl_FragCoord.y), high);
  float line = -cos(6.2831853 * (row + 1.0) / high) * (high == 3.0 ? LINE : 0.6 * LINE);

  int column = int(gl_FragCoord.x) % 3;
  vec3 mask = MASK * (vec3(column == 0, column == 1, column == 2) * 3.0 - 1.0);

  o_color = vec4(sqrt(min(light * (1.0 + room * line) * (1.0 + room * mask), 1.0)), color.a);
}
