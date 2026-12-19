// Section 2 of https://github.com/izulin/thinmatmul/blob/main/main.tex.
// A product [A B] [x y; u v] on each strip. Inputs are BF16, all intermediate sums are FP32.
// CudaKernels.launch uses 256 threads per block.
constexpr int S = 32;
constexpr int WARPS = 256 / S;
using Input = unsigned short;

__device__ float read(const Input* a, int at) {
    return __uint_as_float((unsigned)a[at] << 16);
}

__device__ float sum(float x) {
    for (int d = S / 2; d; d /= 2) x += __shfl_down_sync(0xffffffff, x, d);
    return x;
}

// One warp per input column. Mixing e.g. two columns of norms 1 and 1024 loses
// low bits of the smaller one. Scale by powers of two before mixing them.
extern "C" __global__ void scales(int n, int k, const Input* vectors, float* scale) {
    const int col = blockIdx.x * WARPS + threadIdx.x / S;
    if (col >= n) return;
    const int lane = threadIdx.x % S;
    float peak = 0;
    for (int j = lane; j < k; j += S) peak = fmaxf(peak, fabsf(read(vectors, col * k + j)));
    for (int d = S / 2; d; d /= 2) peak = fmaxf(peak, __shfl_down_sync(0xffffffff, peak, d));
    if (lane == 0) scale[col] = peak == 0 ? 0 : scalbnf(1.f, ilogbf(peak));
}

extern "C" __global__ void strips(int m, int n, int k, const Input* matrix, const Input* vectors,
                                  const float* scale, float2* out) {
    const int lane = threadIdx.x % S, warp = threadIdx.x / S;
    const int rows = (m + S - 1) / S;
    const int strips = (k + 2 * S - 1) / (2 * S);
    const int row = blockIdx.x % rows * S;
    const int strip = blockIdx.x / rows;
    const int base = strip % strips * (2 * S);
    const int col = strip / strips * 2;

    // Extra column for reading an array both ways without bank conflicts.
    __shared__ float a[S][S + 1], bt[S][S + 1];
    __shared__ float p[S][S + 1], q[S][S + 1], r[S][S + 1];
    __shared__ float x[S], y[S], u[S], v[S];
    const int j = base + lane;
    if (warp == 0) {
        x[lane] = j < k && scale[col] ? read(vectors, col * k + j) / scale[col] : 0;
        u[lane] = j + S < k && scale[col] ? read(vectors, col * k + j + S) / scale[col] : 0;
        y[lane] = col + 1 < n && scale[col + 1] && j < k ? read(vectors, (col + 1) * k + j) / scale[col + 1] : 0;
        v[lane] = col + 1 < n && scale[col + 1] && j + S < k ? read(vectors, (col + 1) * k + j + S) / scale[col + 1] : 0;
    }
    for (int i = warp; i < S; i += WARPS) {
        const int index = (row + i) * k + j;
        a[i][lane] = row + i < m && j < k ? read(matrix, index) : 0;
        bt[lane][i] = row + i < m && j + S < k ? read(matrix, index + S) : 0;
    }
    __syncthreads();
    for (int i = warp; i < S; i += WARPS) {
        const float left = a[i][lane], right = bt[i][lane];
        p[i][lane] = left * (x[lane] + v[i]);
        q[i][lane] = right * (y[lane] + u[i]);
        r[i][lane] = (left + right) * (y[lane] + v[i]);
    }
    __syncthreads();
    for (int i = warp; i < S; i += WARPS) {
        if (row + i >= m) break;
        const float ar = sum(a[i][lane]), ac = sum(a[lane][i]);
        const float br = sum(bt[i][lane]), bc = sum(bt[lane][i]);
        // Reduce the very same products by rows and columns. The subtractions
        // remove the unwanted terms that are constant within that reduction.
        const float ax = sum(p[i][lane]) - ar * v[i];
        const float atv = sum(p[lane][i]) - ac * x[i];
        const float bty = sum(q[i][lane]) - br * u[i];
        const float bu = sum(q[lane][i]) - bc * y[i];
        const float ay = (sum(r[i][lane]) - (ar + br) * v[i]) - bty;
        const float bv = (sum(r[lane][i]) - (ac + bc) * y[i]) - atv;
        if (lane == 0) out[strip * m + row + i] = make_float2(ax + bu, ay + bv);
    }
}

// A single writer per pair of results, summing strips in order.
extern "C" __global__ void collect(int m, int n, int k, const float2* parts, const float* scale, float* out) {
    const int at = blockIdx.x * blockDim.x + threadIdx.x;
    const int i = at % m, col = at / m * 2;
    if (col >= n) return;
    const int strips = (k + 2 * S - 1) / (2 * S);
    float2 total = make_float2(0, 0);
    for (int s = 0; s < strips; ++s) {
        const float2 part = parts[(col / 2 * strips + s) * m + i];
        total.x += part.x;
        total.y += part.y;
    }
    out[i * n + col] = total.x * scale[col];
    if (col + 1 < n) out[i * n + col + 1] = total.y * scale[col + 1];
}
