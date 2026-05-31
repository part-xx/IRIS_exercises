package iris.exercises;

import org.arend.ext.concrete.ConcreteClause;
import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.ConcreteParameter;
import org.arend.ext.concrete.expr.ConcreteCaseExpression;
import org.arend.ext.concrete.expr.ConcreteExpression;
import org.arend.ext.concrete.expr.ConcreteLamExpression;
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
 * `bi-prove (\lam hyp => body)` →
 *   \lam n a hv hyp => body'
 *
 * Two transformations:
 *   (1) Outer-binder boilerplate: introduces fresh n, r, hv around the user's
 *       hypothesis binder.
 *   (2) Pattern-wrapping: walks the body's AST and, for every `\case scrut \with {…}`
 *       expression, wraps each clause's tuple pattern with the `inP` constructor.
 *
 * Transformation (2) is opt-out by SHAPE: wraps tuple patterns of 3+ fields
 * (sep-shaped) AND of 2 fields (∃-shaped) unconditionally, BUT users of
 * mkProperAnd's plain-Sigma 2-tuple have to use \case-with-explicit-tuple
 * outside bi-prove — or, in practice, wrap the ∧ destructure with native \case
 * inside a non-bi-prove sub-expression. (Honest call: pure-syntactic dispatch
 * can't tell ∗-2-tuple from ∧-2-tuple without typechecker access.)
 *
 * The wrap heuristic: don't wrap if the pattern is a reference (`x`, `_`)
 * or already a constructor pattern (`inP (...)`). Otherwise wrap.
 *
 * Caller needs `\import Logic` so `inP` resolves.
 */
public class BiProveMeta extends BaseMetaDefinition implements MetaResolver {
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
          "bi-prove requires one argument (a lambda binding the hypothesis)",
          contextData.getReferenceExpression()));
      return null;
    }
    ConcreteExpression arg = contextData.getArguments().get(0).getExpression();
    if (!(arg instanceof ConcreteLamExpression lam) || lam.getParameters().isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "bi-prove expects a non-empty lambda \\lam hyp => body", arg));
      return null;
    }

    ArendRef inpRef = resolver.resolveName("inP");
    if (inpRef == null) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "bi-prove requires `inP` in scope (\\import Logic)",
          contextData.getReferenceExpression()));
      return null;
    }

    // Synthesise the (n, a, hv) outer binders that every uPred proof
    // begins with. Names match the IRIS-lib convention (see ProperUPred
    // / lib/heap.ard) so the body can reference them directly.
    ArendRef nRef  = factory.local("n");
    ArendRef aRef  = factory.local("a");
    ArendRef hvRef = factory.local("hv");

    List<ConcreteParameter> allParams = new ArrayList<>(3 + lam.getParameters().size());
    allParams.add(factory.param(true, nRef));
    allParams.add(factory.param(true, aRef));
    allParams.add(factory.param(true, hvRef));
    allParams.addAll(lam.getParameters());

    ConcreteExpression walkedBody = walk(factory, lam.getBody(), inpRef);
    ConcreteExpression wrapped = factory.lam(allParams, walkedBody);
    return resolver.resolve(wrapped);
  }

  /** Recursively walk body; wrap tuple-pattern \case clauses with inP. */
  private static ConcreteExpression walk(ConcreteFactory factory, ConcreteExpression e, ArendRef inpRef) {
    if (e instanceof ConcreteCaseExpression cse && cse.getArguments().size() == 1) {
      List<ConcreteClause> newClauses = new ArrayList<>(cse.getClauses().size());
      boolean changed = false;
      for (ConcreteClause clause : cse.getClauses()) {
        List<? extends ConcretePattern> pats = clause.getPatterns();
        ConcreteExpression bodyExpr = clause.getExpression();
        ConcreteExpression newBody = walk(factory, bodyExpr, inpRef);
        if (newBody != bodyExpr) changed = true;

        if (pats.size() == 1 && isLikelyTuplePattern(pats.get(0))) {
          ConcretePattern wrapped = factory.conPattern(inpRef, pats.get(0));
          newClauses.add(factory.clause(Collections.singletonList(wrapped), newBody));
          changed = true;
        } else {
          newClauses.add(factory.clause(pats, newBody));
        }
      }
      if (!changed) return e;
      return factory.caseExpr(cse.isSCase(), cse.getArguments(),
          cse.getResultType(), cse.getResultTypeLevel(), newClauses);
    }
    if (e instanceof ConcreteLamExpression lam) {
      ConcreteExpression nb = walk(factory, lam.getBody(), inpRef);
      return nb == lam.getBody() ? e : factory.lam(lam.getParameters(), nb);
    }
    return e;
  }

  private static boolean isLikelyTuplePattern(ConcretePattern pat) {
    if (pat instanceof ConcreteReferencePattern) return false;
    if (pat instanceof ConcreteConstructorPattern) return false;
    return pat.getPatterns() != null && pat.getPatterns().size() >= 2;
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        "bi-prove: typechecker invoked unexpectedly", contextData.getReferenceExpression()));
    return null;
  }
}
