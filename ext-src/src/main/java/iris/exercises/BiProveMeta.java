package iris.exercises;

import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.ConcreteParameter;
import org.arend.ext.concrete.expr.ConcreteExpression;
import org.arend.ext.concrete.expr.ConcreteLamExpression;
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
import java.util.List;

/**
 * `bi-prove (\lam hyp => body)` →
 *   \lam n r hv hyp => body
 *
 * Strips the (n, r, validN) binders required by uPred-model proofs so
 * the user only writes the hypothesis binder. The body's type
 * (e.g. `mkProperSep P Q .upred_holds n r`) reduces to `TruncP (\Sigma ...)`
 * once n and r are concrete, so the body can `\case` on the truncated
 * existential/separation structure with native Arend patterns
 * (wrapping with `inP` where TruncP is involved — that wrapping is NOT
 * stripped by this meta; an inP-aware variant would be a separate pass).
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
    if (!(arg instanceof ConcreteLamExpression lam)) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "bi-prove expects a lambda \\lam hyp => body", arg));
      return null;
    }
    if (lam.getParameters().isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "bi-prove's lambda must bind at least one hypothesis", arg));
      return null;
    }

    ArendRef nRef  = factory.local("n");
    ArendRef rRef  = factory.local("r");
    ArendRef hvRef = factory.local("hv");

    List<ConcreteParameter> allParams = new ArrayList<>(3 + lam.getParameters().size());
    allParams.add(factory.param(true, nRef));
    allParams.add(factory.param(true, rRef));
    allParams.add(factory.param(true, hvRef));
    allParams.addAll(lam.getParameters());

    ConcreteExpression wrapped = factory.lam(allParams, lam.getBody());
    return resolver.resolve(wrapped);
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        "bi-prove: typechecker invoked unexpectedly", contextData.getReferenceExpression()));
    return null;
  }
}
