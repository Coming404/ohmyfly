// 连续导航的光学距离由实际路径控制点求得，与裁剪和细边使用同一条边界。
package com.ohmyfly.ui.glass

/** 三次曲线按最近点计算距离和法线，直边单独计算，避免在长边上运行曲线求解。 */
internal const val CONTINUOUS_GLASS_BOUNDARY = """
uniform float2 glassCorner[10];

float3 glassCurveDistance(float2 p, float2 a, float2 b, float2 c, float2 d) {
    float2 cubic = -a + 3.0*b - 3.0*c + d;
    float2 quadratic = 3.0*a - 6.0*b + 3.0*c;
    float2 linear = 3.0*(b-a);
    float2 chord = d-a;
    float t = clamp(dot(p-a, chord) / max(dot(chord, chord), 0.0001), 0.0, 1.0);
    for (int step = 0; step < 5; ++step) {
        float2 delta = ((cubic*t + quadratic)*t + linear)*t + a-p;
        float2 tangent = (3.0*cubic*t + 2.0*quadratic)*t + linear;
        float2 acceleration = 6.0*cubic*t + 2.0*quadratic;
        float slope = dot(tangent, tangent) + dot(delta, acceleration);
        t = clamp(t - dot(delta, tangent) / max(slope, 0.0001), 0.0, 1.0);
    }
    float2 point = ((cubic*t + quadratic)*t + linear)*t + a;
    float2 tangent = (3.0*cubic*t + 2.0*quadratic)*t + linear;
    float2 normal = float2(-tangent.y, tangent.x);
    normal /= max(length(normal), 0.0001);
    float2 delta = p-point;
    float distance = length(delta);
    float side = dot(delta, normal) < 0.0 ? -1.0 : 1.0;
    return float3(distance > 0.0001 ? delta*side/distance : normal, distance*side);
}

float3 continuousGlassBoundary(float2 p, float2 halfSize) {
    float2 q = abs(p);
    float2 axis = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    // 中心到肩部为抛物线，法线和用于裁剪的三次曲线在接点处相切。
    float joinX = glassCorner[0].x;
    float bow = (halfSize.y - glassCorner[0].y) / max(joinX * joinX, 0.0001);
    float topDistance = q.y - halfSize.y;
    float rightDistance = q.x - halfSize.x;
    if (q.x <= joinX && topDistance >= rightDistance) {
        float slope = 2.0 * bow * q.x;
        float inv = inversesqrt(1.0 + slope * slope);
        return float3(float2(slope, 1.0) * axis * inv, (topDistance + bow * q.x * q.x) * inv);
    }
    if (q.y <= glassCorner[9].y && rightDistance >= topDistance)
        return float3(axis.x, 0.0, rightDistance);
    float3 nearest = glassCurveDistance(q, glassCorner[0], glassCorner[1], glassCorner[2], glassCorner[3]);
    float3 middle = glassCurveDistance(q, glassCorner[3], glassCorner[4], glassCorner[5], glassCorner[6]);
    if (abs(middle.z) < abs(nearest.z)) nearest = middle;
    float3 last = glassCurveDistance(q, glassCorner[6], glassCorner[7], glassCorner[8], glassCorner[9]);
    if (abs(last.z) < abs(nearest.z)) nearest = last;
    return float3(nearest.xy*axis, nearest.z);
}
"""
