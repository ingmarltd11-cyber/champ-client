#version 330
uniform sampler2D InSampler;
uniform sampler2D PreviousSampler;
layout(std140) uniform ChampConfig { vec4 Grade; };
in vec2 texCoord;
out vec4 fragColor;
void main() {
    vec3 current = texture(InSampler, texCoord).rgb;
    vec4 previous = texture(PreviousSampler, texCoord);
    fragColor = vec4(mix(current, previous.rgb, Grade.x * previous.a), 1.0);
}
