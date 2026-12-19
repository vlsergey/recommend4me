// ByteVectors.halves: two little-endian scale bytes followed by signed coordinates.
// Use the same division and FP16 rounding even when the kernel compiler enables fast math.
extern "C" __global__ void unpack_texts(long long n, int dim, const signed char *src, unsigned short *out) {
    long long t = (long long)blockIdx.x * blockDim.x + threadIdx.x;
    if (t >= n) return;
    const signed char *row = src + (t / dim) * (dim + 2);
    unsigned short h = (unsigned char)row[0] | ((unsigned short)(unsigned char)row[1] << 8);
    float scale;
    asm("cvt.f32.f16 %0, %1;" : "=f"(scale) : "h"(h));
    float value = (float)row[2 + t % dim] * __fdiv_rn(scale, 127.0f);
    asm("cvt.rn.f16.f32 %0, %1;" : "=h"(h) : "f"(value));
    out[t] = h;
}
