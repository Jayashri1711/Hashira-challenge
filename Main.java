import java.io.*;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;



public class Main {
    
    static final class Fraction {
        final BigInteger num;
        final BigInteger den; 

        Fraction(BigInteger n, BigInteger d) {
            if (d.signum() == 0) throw new ArithmeticException("zero denominator");
            if (d.signum() < 0) { n = n.negate(); d = d.negate(); }
            BigInteger g = n.gcd(d);
            if (!g.equals(BigInteger.ONE)) { n = n.divide(g); d = d.divide(g); }
            this.num = n;
            this.den = d;
        }
        Fraction(long v) { this(BigInteger.valueOf(v), BigInteger.ONE); }
        static Fraction of(BigInteger v) { return new Fraction(v, BigInteger.ONE); }
        static Fraction zero() { return new Fraction(BigInteger.ZERO, BigInteger.ONE); }
        boolean isZero() { return num.equals(BigInteger.ZERO); }
        Fraction add(Fraction o) { return new Fraction(num.multiply(o.den).add(o.num.multiply(den)), den.multiply(o.den)); }
        Fraction sub(Fraction o) { return new Fraction(num.multiply(o.den).subtract(o.num.multiply(den)), den.multiply(o.den)); }
        Fraction mul(Fraction o) { return new Fraction(num.multiply(o.num), den.multiply(o.den)); }
        Fraction div(Fraction o) { if (o.num.equals(BigInteger.ZERO)) throw new ArithmeticException("divide by zero"); return new Fraction(num.multiply(o.den), den.multiply(o.num)); }
        @Override public boolean equals(Object obj) { if (!(obj instanceof Fraction)) return false; Fraction o = (Fraction)obj; return num.equals(o.num) && den.equals(o.den); }
        @Override public String toString() { return den.equals(BigInteger.ONE) ? num.toString() : (num.toString() + "/" + den.toString()); }
    }

    public static void main(String[] args) throws Exception {
        List<String> files = new ArrayList<>();
        if (args.length > 0) {
            for (String a : args) files.add(a);
        } else {
            
            File dir = new File(".");
            File[] list = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".json"));
            if (list != null) for (File f : list) files.add(f.getName());
            if (files.isEmpty()) {
                System.err.println("No input JSON files found. Provide filenames as arguments or run in a folder with .json files.");
                return;
            }
        }

        for (String fname : files) {
            try {
                String json = Files.readString(Path.of(fname));
                ProcessResult res = processJson(json);
       
                System.out.print("{\"file\":\"");
                System.out.print(escapeJsonString(fname));
                System.out.print("\",\"outliers\":[");
                for (int i = 0; i < res.outliers.size(); ++i) {
                    if (i > 0) System.out.print(",");
                    System.out.print(res.outliers.get(i));
                }
                System.out.println("]}");
            } catch (Exception ex) {
                
                String msg = ex.getMessage();
                System.out.println("{\"file\":\"" + escapeJsonString(fname) + "\",\"error\":\"" + escapeJsonString(msg == null ? ex.toString() : msg) + "\"}");
            }
        }
    }

    static String escapeJsonString(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

   
    static final class ProcessResult {
        List<Integer> inliers = new ArrayList<>();
        List<Integer> outliers = new ArrayList<>();
    }

    static ProcessResult processJson(String json) throws Exception {
        
        Pattern keysPattern = Pattern.compile("\"keys\"\\s*:\\s*\\{[^}]*?\"n\"\\s*:\\s*(\\d+)\\s*,\\s*\"k\"\\s*:\\s*(\\d+)[^}]*?\\}", Pattern.DOTALL);
        Matcher km = keysPattern.matcher(json);
        if (!km.find()) throw new IllegalArgumentException("Invalid input: missing keys n and k");
        int n = Integer.parseInt(km.group(1));
        int k = Integer.parseInt(km.group(2));

        Pattern entryPattern = Pattern.compile("\"(\\d+)\"\\s*:\\s*\\{[^}]*?\"base\"\\s*:\\s*\"(\\d+)\"[^}]*?\"value\"\\s*:\\s*\"([^\"\\n\\r]+)\"[^}]*?\\}", Pattern.DOTALL);
        Matcher em = entryPattern.matcher(json);
        TreeMap<Integer, BigInteger> points = new TreeMap<>();
        boolean hadErrors = false;
        StringBuilder errSb = new StringBuilder();
        while (em.find()) {
            int key = Integer.parseInt(em.group(1));
            int base = Integer.parseInt(em.group(2));
            String valStr = em.group(3).trim().toLowerCase();
            try {
                BigInteger y = new BigInteger(valStr, base);
                points.put(key, y);
            } catch (Exception ex) {
                hadErrors = true;
                errSb.append("Invalid value for key ").append(key).append(" with base ").append(base).append(": ").append(valStr).append("; ");
            }
        }
        if (hadErrors) throw new IllegalArgumentException(errSb.toString());
        if (points.size() < k) throw new IllegalArgumentException("Insufficient points to determine polynomial (need at least k points).");

        List<Integer> xsAll = new ArrayList<>(points.keySet());
        List<BigInteger> ysAll = new ArrayList<>(points.values());
        int m = xsAll.size();

        
        List<int[]> combos = new ArrayList<>();
        int[] idxs = new int[m]; for (int i = 0; i < m; ++i) idxs[i] = i;
        generateCombinations(idxs, 0, k, new int[k], 0, combos);

        Fraction[] bestCoeffs = null;
        boolean[] bestInliers = null;

        for (int[] combo : combos) {
            BigInteger[] xs = new BigInteger[k];
            BigInteger[] ys = new BigInteger[k];
            for (int i = 0; i < k; ++i) {
                xs[i] = BigInteger.valueOf(xsAll.get(combo[i]));
                ys[i] = ysAll.get(combo[i]);
            }
            Fraction[] coeffs = solveVandermondeExact(xs, ys);
            if (coeffs == null) continue;
            boolean[] inliers = new boolean[m];
            int inlierCount = 0;
            for (int i = 0; i < m; ++i) {
                Fraction pred = evalPoly(coeffs, BigInteger.valueOf(xsAll.get(i)));
                Fraction actual = new Fraction(ysAll.get(i), BigInteger.ONE);
                if (pred.equals(actual)) { inliers[i] = true; inlierCount++; } else inliers[i] = false;
            }
            if (bestCoeffs == null || inlierCount > countTrue(bestInliers)) {
                bestCoeffs = coeffs;
                bestInliers = inliers;
            }
            if (countTrue(bestInliers) == m) break; 
        }

        if (bestCoeffs == null) throw new IllegalArgumentException("Could not determine a polynomial model from the data.");

        ProcessResult result = new ProcessResult();
        for (int i = 0; i < m; ++i) {
            if (bestInliers[i]) result.inliers.add(xsAll.get(i));
            else result.outliers.add(xsAll.get(i));
        }
        return result;
    }

    static int countTrue(boolean[] arr) { if (arr == null) return 0; int c = 0; for (boolean b : arr) if (b) c++; return c; }

    static void generateCombinations(int[] arr, int pos, int k, int[] cur, int start, List<int[]> out) {
        if (pos == k) { out.add(cur.clone()); return; }
        for (int i = start; i <= arr.length - (k - pos); ++i) { cur[pos] = arr[i]; generateCombinations(arr, pos+1, k, cur, i+1, out); }
    }

    
    static Fraction[] solveVandermondeExact(BigInteger[] xs, BigInteger[] ys) {
        int n = xs.length;
        Fraction[][] A = new Fraction[n][n+1];
        for (int i = 0; i < n; ++i) {
            for (int j = 0; j < n; ++j) {
                BigInteger power = xs[i].pow(n-1-j);
                A[i][j] = new Fraction(power, BigInteger.ONE);
            }
            A[i][n] = new Fraction(ys[i], BigInteger.ONE);
        }

        int row = 0;
        for (int col = 0; col < n && row < n; ++col) {
            int sel = -1;
            for (int r = row; r < n; ++r) if (!A[r][col].isZero()) { sel = r; break; }
            if (sel == -1) continue;
            if (sel != row) { Fraction[] tmp = A[sel]; A[sel] = A[row]; A[row] = tmp; }
            Fraction pivot = A[row][col];
            for (int c = col; c <= n; ++c) A[row][c] = A[row][c].div(pivot);
            for (int r = 0; r < n; ++r) {
                if (r == row) continue;
                Fraction factor = A[r][col];
                if (factor.isZero()) continue;
                for (int c = col; c <= n; ++c) A[r][c] = A[r][c].sub(A[row][c].mul(factor));
            }
            row++;
        }

       
        for (int r = 0; r < n; ++r) {
            boolean allZero = true;
            for (int c = 0; c < n; ++c) if (!A[r][c].isZero()) { allZero = false; break; }
            if (allZero && !A[r][n].isZero()) return null; 
            if (allZero) return null; 
        }

        Fraction[] sol = new Fraction[n];
        for (int i = 0; i < n; ++i) sol[i] = A[i][n];
        return sol;
    }

    static Fraction evalPoly(Fraction[] coeffs, BigInteger x) {
        Fraction res = Fraction.zero();
        Fraction fx = new Fraction(x, BigInteger.ONE);
        for (Fraction c : coeffs) res = res.mul(fx).add(c);
        return res;
    }

    static final class FractionHelper {
        static Fraction of(BigInteger n) { return new Fraction(n, BigInteger.ONE); }
    }

   
    static Fraction newFraction(BigInteger n, BigInteger d) { return new Fraction(n, d); }
}

