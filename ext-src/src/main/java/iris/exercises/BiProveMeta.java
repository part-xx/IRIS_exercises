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
 * the user only writes the hypothesis binder.
 *
 * KNOWN LIMITATION: doesn't auto-wrap `inP` on TruncP-truncated tuples
 * and case patterns. Attempted via @Dependency + DependencyMetaTypechecker
 * but hit two structural blockers:
 *   1) @Dependency name resolution requires the meta's containing module
 *      to import the names' source (Logic for TruncP/inP); registering
 *      the meta in a stand-alone module gives it empty scope, and adding
 *      an .ard file for the module shadows the Java-registered metas.
 *   2) Registering the meta under arend-lib's Logic module triggers
 *      IllegalArgumentException (can't extend another library's module).
 *
 * A proper fix would either: extend Arend's @Dependency to consult global
 * scope across libraries; create a stub .ard file that re-exports the
 * Java-side metas; or ship the meta inside a library that itself imports
 * arend-lib (so its module naturally has Logic in scope).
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
