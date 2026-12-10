// THE MOVES OF THE SEARCHES OF A ROUND ON THE CARD (SearchOnCard): the dots and the axpys of the two-loop recursion of
// limited-memory BFGS, whose scalars stay in the card's memory — cuBLAS hands a dot's sum to the processor, which waits
// for the card to reach it, and of the forty dots and axpys of a step every one of them was such a wait (tens of
// microseconds each under Windows). Here a dot writes its sum where the vectors are and the axpy that follows reads it
// there.
//
// AND ONE LAUNCH DOES THE SAME OPERATION OF EVERY SLOT OF THE ROUND: the searches of the folds move in step, so what
// was five launches of a slot each is one of them all. Every slot's part is told in one int of its own (Asked below):
// which of its vectors the two sides are, which of its numbers the multiplier and the sum, and whether it takes part at
// all — a slot whose search is done, or whose remembered steps are fewer, simply does not.
//
// The two loops themselves cannot be taken together: the α of a step is of the direction the step before it changed.
//
// The vectors of a slot are its own block, one after another: slot * VECTORS + which, of n numbers each; its numbers
// likewise, slot * SCALARS + which.

#define BLOCK 256

// The slots of a round at most: the folds of a fitting are five (BilinearSuggester.FOLDS)
#define SLOTS 8

// What a slot's int tells (SearchOnCard.asked): the vectors of the two sides, the numbers of the multiplier and of the
// sum, and whether the slot takes part
#define SIDE_A(a) ((a) & 31)
#define SIDE_B(a) (((a) >> 5) & 31)
#define TIMES(a) ((((a) >> 10) & 63) - 1)
#define INTO(a) ((((a) >> 16) & 63) - 1)
#define TAKES_PART(a) (((a) >> 22) & 1)

// Where a slot's vector is
#define VECTOR(slot, which, vectors, n) ((long long)((slot) * (vectors) + (which)) * (n))

// Where a slot's number is
#define NUMBER(slot, which, scalars) ((slot) * (scalars) + (which))

// The partial sums of the dots of every slot: parts of them a slot, every slot's one after another. Read by dots_told.
extern "C" __global__ __launch_bounds__(BLOCK, BLOCKS_A_MULTIPROCESSOR) void dots_partials(
    const float* all, const long long n, const int vectors, const int blocks_each, float* partials, const int a0,
    const int a1, const int a2, const int a3, const int a4, const int a5, const int a6, const int a7) {
    const int asked[SLOTS] = {a0, a1, a2, a3, a4, a5, a6, a7};
    const int slot = blockIdx.x / blocks_each;
    const int mine = asked[slot];
    __shared__ float shared[BLOCK];
    float own = 0.0f;
    if (TAKES_PART(mine)) {
        const long long at = (long long)(blockIdx.x % blocks_each) * BLOCK + threadIdx.x;
        if (at < n) {
            const float* a = all + VECTOR(slot, SIDE_A(mine), vectors, n);
            const float* b = all + VECTOR(slot, SIDE_B(mine), vectors, n);
            own = a[at] * b[at];
        }
    }
    shared[threadIdx.x] = own;
    __syncthreads();
    for (int half = BLOCK / 2; half > 0; half >>= 1) {
        if (threadIdx.x < half) shared[threadIdx.x] += shared[threadIdx.x + half];
        __syncthreads();
    }
    if (threadIdx.x == 0) partials[blockIdx.x] = shared[0];
}

// The sum of every slot's parts, times a number of its own where it is told, into a number of its own: a block a slot
extern "C" __global__ void dots_told(
    const float* partials, const int parts, float* scalars, const int scalars_each, const int a0, const int a1,
    const int a2, const int a3, const int a4, const int a5, const int a6, const int a7) {
    const int asked[SLOTS] = {a0, a1, a2, a3, a4, a5, a6, a7};
    const int slot = blockIdx.x;
    const int mine = asked[slot];
    if (!TAKES_PART(mine)) return;
    __shared__ float shared[BLOCK];
    float own = 0.0f;
    for (int k = threadIdx.x; k < parts; k += BLOCK) own += partials[slot * parts + k];
    shared[threadIdx.x] = own;
    __syncthreads();
    for (int half = BLOCK / 2; half > 0; half >>= 1) {
        if (threadIdx.x < half) shared[threadIdx.x] += shared[threadIdx.x + half];
        __syncthreads();
    }
    if (threadIdx.x == 0) {
        const float sum = shared[0];
        const int times = TIMES(mine);
        scalars[NUMBER(slot, INTO(mine), scalars_each)] =
            times < 0 ? sum : sum * scalars[NUMBER(slot, times, scalars_each)];
    }
}

// Of every slot: a[side A] = (keep ? a[side A] : 0) + c · a[side B], times one of its numbers less another where it
// has them (the axpys of the recursion, whose multipliers the dots left here), or c alone (what the processor knows)
extern "C" __global__ __launch_bounds__(BLOCK, BLOCKS_A_MULTIPROCESSOR) void adds(
    float* all, const long long n, const int vectors, const int blocks_each, const float* scalars,
    const int scalars_each, const float c, const int keep, const int a0, const int a1, const int a2, const int a3,
    const int a4, const int a5, const int a6, const int a7) {
    const int asked[SLOTS] = {a0, a1, a2, a3, a4, a5, a6, a7};
    const int slot = blockIdx.x / blocks_each;
    const int mine = asked[slot];
    if (!TAKES_PART(mine)) return;
    const long long at = (long long)(blockIdx.x % blocks_each) * BLOCK + threadIdx.x;
    if (at >= n) return;
    const int times = TIMES(mine);
    float coef = c;
    if (times >= 0) {
        const int minus = INTO(mine);
        coef = c *
            (scalars[NUMBER(slot, times, scalars_each)] -
             (minus < 0 ? 0.0f : scalars[NUMBER(slot, minus, scalars_each)]));
    }
    float* d = all + VECTOR(slot, SIDE_A(mine), vectors, n);
    const float* v = all + VECTOR(slot, SIDE_B(mine), vectors, n);
    d[at] = (keep ? d[at] : 0.0f) + coef * v[at];
}

// Of every slot: a[side A] *= scalars[times] / scalars[into]
extern "C" __global__ __launch_bounds__(BLOCK, BLOCKS_A_MULTIPROCESSOR) void scales_by_ratio(
    float* all, const long long n, const int vectors, const int blocks_each, const float* scalars,
    const int scalars_each, const int a0, const int a1, const int a2, const int a3, const int a4, const int a5,
    const int a6, const int a7) {
    const int asked[SLOTS] = {a0, a1, a2, a3, a4, a5, a6, a7};
    const int slot = blockIdx.x / blocks_each;
    const int mine = asked[slot];
    if (!TAKES_PART(mine)) return;
    const long long at = (long long)(blockIdx.x % blocks_each) * BLOCK + threadIdx.x;
    if (at >= n) return;
    const float c =
        scalars[NUMBER(slot, TIMES(mine), scalars_each)] / scalars[NUMBER(slot, INTO(mine), scalars_each)];
    all[VECTOR(slot, SIDE_A(mine), vectors, n) + at] *= c;
}

// Of every slot: its vector read from the five pieces of the point or of the gradient there (SlotsOnCard), or written
// to them when told so (out) — the pieces of a slot one after another in the vector, every slot's own part of a piece
// at its own place in it. Five copies a slot became this one launch of them all.
extern "C" __global__ __launch_bounds__(BLOCK, BLOCKS_A_MULTIPROCESSOR) void moves_pieces(
    float* all, const long long n, const int vectors, const int blocks_each, float* p0, float* p1, float* p2,
    float* p3, float* p4, const int n0, const int n1, const int n2, const int n3, const int out, const int a0,
    const int a1, const int a2, const int a3, const int a4, const int a5, const int a6, const int a7) {
    const int asked[SLOTS] = {a0, a1, a2, a3, a4, a5, a6, a7};
    const int slot = blockIdx.x / blocks_each;
    const int mine = asked[slot];
    if (!TAKES_PART(mine)) return;
    const long long at = (long long)(blockIdx.x % blocks_each) * BLOCK + threadIdx.x;
    if (at >= n) return;
    // The piece this number is of, and where it is in that piece
    float* piece;
    long long within;
    if (at < n0) {
        piece = p0;
        within = at;
    } else if (at < n0 + n1) {
        piece = p1;
        within = at - n0;
    } else if (at < n0 + n1 + n2) {
        piece = p2;
        within = at - n0 - n1;
    } else if (at < n0 + n1 + n2 + n3) {
        piece = p3;
        within = at - n0 - n1 - n2;
    } else {
        piece = p4;
        within = at - n0 - n1 - n2 - n3;
    }
    const long long size = at < n0 ? n0
        : (at < n0 + n1 ? n1
        : (at < n0 + n1 + n2 ? n2 : (at < n0 + n1 + n2 + n3 ? n3 : n - n0 - n1 - n2 - n3)));
    float* there = piece + (long long)slot * size + within;
    float* here = all + VECTOR(slot, SIDE_A(mine), vectors, n) + at;
    if (out) *there = *here; else *here = *there;
}

// A number of a slot's own set to what the processor tells, without a copy of its own
extern "C" __global__ void scalar_set(float* scalars, const int at, const float value) {
    if (threadIdx.x == 0 && blockIdx.x == 0) scalars[at] = value;
}
