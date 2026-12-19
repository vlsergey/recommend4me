"""Test the rounding of the two-column construction in section 2 of
Przemysław Uznański, Thin Matrix Multiplication in O(N²) Time (2026).
https://github.com/izulin/thinmatmul/blob/main/main.tex

Run with Python and NumPy. Uses synthetic data. The CUDA experiment
in libs/matrix keeps the sums in FP32. Here we also test the cost in
accuracy of packing mixed operands back into BF16.
"""
import numpy as np


def bf16(x):
    """Round finite FP32 values to the nearest BF16 (ties to even), unpack to FP32."""
    u = np.asarray(x, dtype=np.float32).view(np.uint32)
    r = (u + np.uint32(0x7fff) + ((u >> 16) & 1)) & np.uint32(0xffff0000)
    return r.view(np.float32)


def same(x):
    return x


def two_ways(m, a, b, pack=same):
    """Compute M @ a and M.T @ b together."""
    # Column and row reductions share each product. All reductions use the input
    # precision. Only the operands of the large product are optionally repacked.
    m = pack(m)
    p = m * pack(a[None, :] + b[:, None])
    return p.sum(axis=1) - m.sum(axis=1) * b, p.sum(axis=0) - m.sum(axis=0) * a


def two_columns(matrix, panel, pack=same):
    n = len(matrix)
    if n % 2 or matrix.shape != (n, n) or panel.shape != (n, 2):
        raise ValueError("Expected even N and shapes (N, N), (N, 2)")
    x, y = panel[:n // 2].T
    u, v = panel[n // 2:].T
    rows = []
    for strip in np.vsplit(matrix, 2):
        a, b = np.hsplit(strip, 2)
        ax, atv = two_ways(a, x, v, pack)
        bty, bu = two_ways(b.T, y, u, pack)
        left, right = two_ways(a + b.T, y, v, pack)
        rows.append(np.column_stack((ax + bu, (left - bty) + (right - atv))))
    return np.vstack(rows)


def scaled(matrix, panel):
    # Match column magnitudes with powers of two before mixing them.
    mag = np.max(np.abs(panel), axis=0)
    _, powers = np.frexp(mag)
    return np.ldexp(two_columns(matrix, np.ldexp(panel, -powers), bf16), powers)


def trial(n, kind, rng):
    # BF16 inputs common to all methods. FP64 reference on those exact inputs.
    a = bf16(rng.normal(size=(n, n)) / np.sqrt(n))
    x = bf16(rng.normal(size=(n, 2)))
    if kind == "positive":
        a, x = abs(a), abs(x)
    if kind == "unequal":
        x[:, 0] /= 1024
    exact = a.astype(np.float64) @ x.astype(np.float64)
    results = [
        ("direct FP32 accumulation", a @ x),
        ("shared FP32 intermediate sums", two_columns(a, x)),
        ("shared BF16 intermediate inputs", two_columns(a, x, bf16)),
        ("shared BF16 scaled columns", scaled(a, x)),
    ]
    for name, out in results:
        error = np.linalg.norm(out - exact, axis=0)
        rel = error / np.linalg.norm(exact, axis=0)
        if not np.isfinite(rel).all():
            raise ArithmeticError(f"Nonfinite output for {kind} with {name}")
        print(f"{n:4} {kind:8} {name:33} {rel[0]:.6g} {rel[1]:.6g}")


if __name__ == "__main__":
    # Halfway above the first two consecutive BF16 values at 1.0.
    np.testing.assert_array_equal(bf16([1 + 1 / 256, 1 + 3 / 256]), [1, 1 + 1 / 64])
    rng = np.random.default_rng(20261219)
    for n in range(2, 130, 2):
        a = rng.integers(-32, 33, size=(n, n), dtype=np.int64)
        x = rng.integers(-32, 33, size=(n, 2), dtype=np.int64)
        np.testing.assert_array_equal(two_columns(a, x), a @ x)
    print("64 integer checks passed")
    print("size case     calculation                        relative L2 error for columns 1 and 2")
    for n in [128, 1024]:
        shared = 6 * ((n // 2) ** 2 + n)
        print(f"Products: direct {2 * n * n}, two columns {shared}")
        for kind in ("centered", "positive", "unequal"):
            trial(n, kind, rng)
