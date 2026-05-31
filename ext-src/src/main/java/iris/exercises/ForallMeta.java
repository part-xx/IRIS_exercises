package iris.exercises;

/**
 * `∀ \Sigma (x1 : T1) ... (xN : TN) body` →
 *   forall T1 (\lam x1 => forall T2 (\lam x2 => ... forall TN (\lam xN => body)))
 *
 * Symmetric to ∃. Caller needs `\import interface` so `forall` resolves.
 */
public class ForallMeta extends ExistsMeta {
  public ForallMeta() { super("forall"); }
}
