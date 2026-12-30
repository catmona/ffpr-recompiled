#version 450
// The screen of an old handheld, in one pass over the finished picture: a fine dark seam between its cells. Our own work, under the
// licence of this repository (MIT); what goes in and the gamma ramp are as in DXVK's dxvk_present_frag_blit.frag (zlib licence,
// https://github.com/doitsujin/dxvk).
//
// As in hp_filter_tv.frag the factors of one cell add up to none in each direction and a cell has whole pixels of the screen, so the
// picture keeps its light, an even area stays even, and what is bright gets less of it.

layout(constant_id = 1) const bool s_gamma_bound = true;

layout(binding = 0) uniform sampler2D s_image;    // (its coordinates are pixels)
layout(binding = 1) uniform sampler1D s_gamma;

layout(location = 0) in  vec2 i_coord;
layout(location = 0) out vec4 o_color;

const float CELLS = 360.0;     // from top to bottom, as many as the rows of the games' maps
const float SEAM  = 0.3;       // how much light a seam gives away

void main() {
  vec2 size = vec2(textureSize(s_image, 0));
  vec4 color = textureLod(s_image, clamp(i_coord * size, vec2(0.5), size - 0.5), 0.0);

  if (s_gamma_bound) {
    color = vec4(
      texture(s_gamma, color.r).r,
      texture(s_gamma, color.g).g,
      texture(s_gamma, color.b).b,
      color.a);
  }

  vec3 light = color.rgb * color.rgb;
  float most = max(light.r, max(light.g, light.b)), room = 1.0 - most * most;

  float cell = max(2.0, round(1.0 / (abs(dFdy(i_coord.y)) * CELLS)));
  vec2 seam = -cos(6.2831853 * (mod(floor(gl_FragCoord.xy), cell) + 1.0) / cell) * (cell == 3.0 ? SEAM : 0.6 * SEAM);

  o_color = vec4(sqrt(min(light * (1.0 + room * seam.x) * (1.0 + room * seam.y), 1.0)), color.a);
}
