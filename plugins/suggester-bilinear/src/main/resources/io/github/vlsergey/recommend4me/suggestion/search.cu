// THE NUMBERS OF A SEARCH ON THE CARD (SearchOnCard): the dots and the axpys of the two-loop recursion of
// limited-memory BFGS, whose scalars stay in the card's memory. cuBLAS hands a dot's sum to the processor, which waits
// for the card to reach it — and of the forty dots and axpys of a step every one of them was such a wait: under
// Windows (WDDM) tens of microseconds each, and of a model of half a million numbers the moves of five searches took
// 20 ms a step where the processor's own SIMD took 17 (2026-12-10, SearchMovesBench). Here a dot writes its sum where
// the vectors are and the axpy that follows reads it there, so a step of the recursion is launches alone.
//
// The two loops cannot be taken together: the α of a step is of the direction the step before it changed. What a
// launch does take together is the same operation of every slot of the round — the searches of the folds move in step
// — every slot's own vectors, numbers and length told to it.

#define BLOCK 256

// The partial sums of a dot, one of every block: reduced by whoever reads them (dot_told)
extern "C" __global__ __launch_bounds__(BLOCK, BLOCKS_A_MULTIPROCESSOR) void dot_partials(
    const float* a, const float* b, const long long n, float* partials) {
    __shared__ float shared[BLOCK];
    const long long at = (long long)blockIdx.x * BLOCK + threadIdx.x;
    shared[threadIdx.x] = at < n ? a[at] * b[at] : 0.0f;
    __syncthreads();
    for (int half = BLOCK / 2; half > 0; half >>= 1) {
        if (threadIdx.x < half) shared[threadIdx.x] += shared[threadIdx.x + half];
        __syncthreads();
    }
    if (threadIdx.x == 0) partials[blockIdx.x] = shared[0];
}

// out = times * sum of the parts (times of nowhere, told by a negative at, is one): one block of its own, the parts of
// a dot of half a million numbers being two thousand
extern "C" __global__ void dot_told(
    const float* partials, const int parts, float* scalars, const int times, const int out) {
    __shared__ float shared[BLOCK];
    float own = 0.0f;
    for (int k = threadIdx.x; k < parts; k += BLOCK) own += partials[k];
    shared[threadIdx.x] = own;
    __syncthreads();
    for (int half = BLOCK / 2; half > 0; half >>= 1) {
        if (threadIdx.x < half) shared[threadIdx.x] += shared[threadIdx.x + half];
        __syncthreads();
    }
    if (threadIdx.x == 0) {
        float sum = shared[0];
        scalars[out] = times < 0 ? sum : scalars[times] * sum;
    }
}

// d += sign * (scalars[times] - scalars[minus]) * v; minus of nowhere (a negative at) is nought
extern "C" __global__ __launch_bounds__(BLOCK, BLOCKS_A_MULTIPROCESSOR) void add_times(
    float* d, const float* v, const long long n, const float* scalars, const int times, const int minus,
    const float sign) {
    const long long at = (long long)blockIdx.x * BLOCK + threadIdx.x;
    if (at >= n) return;
    const float c = sign * (scalars[times] - (minus < 0 ? 0.0f : scalars[minus]));
    d[at] += c * v[at];
}

// d *= scalars[over] / scalars[by]
extern "C" __global__ __launch_bounds__(BLOCK, BLOCKS_A_MULTIPROCESSOR) void scale_by_ratio(
    float* d, const long long n, const float* scalars, const int over, const int by) {
    const long long at = (long long)blockIdx.x * BLOCK + threadIdx.x;
    if (at >= n) return;
    d[at] *= scalars[over] / scalars[by];
}

// scalars[at] = value: a number the processor tells, written without a copy of its own
extern "C" __global__ void scalar_set(float* scalars, const int at, const float value) {
    if (threadIdx.x == 0 && blockIdx.x == 0) scalars[at] = value;
}
