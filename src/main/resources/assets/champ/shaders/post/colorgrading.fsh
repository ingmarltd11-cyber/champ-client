#version 330
uniform sampler2D InSampler;
layout(std140) uniform ChampConfig { vec4 Grade; };
in vec2 texCoord;
out vec4 fragColor;
void main() {
    vec3 current = texture(InSampler, texCoord).rgb;
    float luma = dot(current, vec3(0.2126, 0.7152, 0.0722));
    fragColor = vec4(clamp(mix(vec3(luma), current, Grade.w) * Grade.rgb, 0.0, 1.0), 1.0);
}
