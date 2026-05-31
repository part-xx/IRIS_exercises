package iris.exercises;

import org.arend.ext.concrete.ConcreteClause;
import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.expr.ConcreteCaseExpression;
import org.arend.ext.concrete.expr.ConcreteExpression;
import org.arend.ext.concrete.pattern.ConcreteConstructorPattern;
import org.arend.ext.concrete.pattern.ConcretePattern;
import org.arend.ext.concrete.pattern.ConcreteReferencePattern;
import org.arend.ext.error.TypecheckingError;
import org.arend.ext.reference.ArendRef;
import org.arend.ext.reference.ExpressionResolver;
import org.arend.ext.typechecking.BaseMetaDefinition;
import org.arend.ext.typechecking.ContextData;
import org.arend.ext.typechecking.ExpressionTypechecker;
import org.arend.ext.typechecking.MetaResolver;
import org.arend.ext.typechecking.TypedExpression;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * `bi-case (\case scrut \with { | (p1, …, pn) => body | … })` →
 *   \case scrut \with { | inP (p1, …, pn) => body' | … }
 *
 * Wraps tuple patterns with the `inP` constructor — useful when the
 * scrutinee is `TruncP (\Sigma …)` (e.g. `(mkProperSep _ _).upred_holds n r`).
 *
 * Tuple-pattern detection is structural: a pattern with 2+ sub-patterns
 * that's not itself already a constructor or a reference pattern. Reference
 * patterns (`x`, `_`) and constructor patterns (`inP …`) pass through.
 *
 * Caller needs `\import Logic` so `inP` resolves in their scope.
 */
public class BiCaseMeta extends BaseMetaDefinition implements MetaResolver {
  @Override
  public boolean @Nullable [] argumentExplicitness() {
    return new boolean[] { true };
  }

  @Override
  public @Nullable ConcreteExpression resolvePrefix(@NotNull ExpressionResolver resolver,
                                                    @NotNull ContextData contextData) {
    ConcreteFactory factory = contextData.getFactory();
    if (contextData.getArguments().isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "bi-case requires a single argument (a \\case expression)",
          contextData.getReferenceExpression()));
      return null;
    }
    ConcreteExpression arg = contextData.getArguments().get(0).getExpression();
    if (!(arg instanceof ConcreteCaseExpression cse)) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "bi-case expects `\\case scrut \\with { | ... => ... }`", arg));
      return null;
    }

    ArendRef inpRef = resolver.resolveName("inP");
    if (inpRef == null) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "bi-case requires `inP` in scope (\\import Logic)",
          contextData.getReferenceExpression()));
      return null;
    }

    List<ConcreteClause> newClauses = new ArrayList<>(cse.getClauses().size());
    boolean changed = false;
    for (ConcreteClause clause : cse.getClauses()) {
      List<? extends ConcretePattern> pats = clause.getPatterns();
      if (pats.size() == 1 && isLikelyTuplePattern(pats.get(0))) {
        ConcretePattern wrapped = factory.conPattern(inpRef, pats.get(0));
        newClauses.add(factory.clause(Collections.singletonList(wrapped),
            clause.getExpression()));
        changed = true;
      } else {
        newClauses.add(clause);
      }
    }

    ConcreteExpression rebuilt = changed
        ? factory.caseExpr(cse.isSCase(), cse.getArguments(),
            cse.getResultType(), cse.getResultTypeLevel(), newClauses)
        : (ConcreteExpression) cse;
    return resolver.resolve(rebuilt);
  }

  private static boolean isLikelyTuplePattern(ConcretePattern pat) {
    if (pat instanceof ConcreteReferencePattern) return false;
    if (pat instanceof ConcreteConstructorPattern) return false;
    List<? extends ConcretePattern> sub = pat.getPatterns();
    return sub != null && sub.size() >= 2;
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        "bi-case: typechecker invoked unexpectedly", contextData.getReferenceExpression()));
    return null;
  }
}
