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
 * Strips the boilerplate (n, r, validN) binders required by uPred-model
 * proofs. The user writes only the hypothesis binder; the meta inserts the
 * step-index, resource, and validity binders fresh in front.
 *
 * `body` may freely \case-pattern-match on hyp's truncated existential/
 * separating structure since hyp's type (e.g. `mkProperSep P Q .upred_holds n r`)
 * reduces to a `TruncP (\Sigma ...)` once n and r are concrete.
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

    // Flatten the user's lambda parameters — these become the "hypothesis"
    // parameter(s); pattern destructuring (\lam (hp, hq) => …) carries through
    // because we just re-use the same ConcreteParameters.
    List<? extends ConcreteParameter> userParams = lam.getParameters();
    if (userParams.isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "bi-prove's lambda must bind at least one hypothesis", arg));
      return null;
    }

    // Fresh binders for n, r, hv.
    ArendRef nRef  = factory.local("n");
    ArendRef rRef  = factory.local("r");
    ArendRef hvRef = factory.local("hv");

    List<ConcreteParameter> allParams = new ArrayList<>(3 + userParams.size());
    allParams.add(factory.param(true, nRef));
    allParams.add(factory.param(true, rRef));
    allParams.add(factory.param(true, hvRef));
    allParams.addAll(userParams);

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
