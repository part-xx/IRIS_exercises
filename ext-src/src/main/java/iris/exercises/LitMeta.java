package iris.exercises;

import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.expr.ConcreteExpression;
import org.arend.ext.concrete.expr.ConcreteNumberExpression;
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

/**
 * `lit n` → Val (LitV (LitInt n)) for a numeric literal `n`. Saves the
 * `Val (LitV (LitInt …))` triple-wrap when injecting integer constants.
 *
 * Caller needs `\import lang` so Val, LitV, LitInt resolve.
 */
public class LitMeta extends BaseMetaDefinition implements MetaResolver {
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
          "lit requires one numeric argument", contextData.getReferenceExpression()));
      return null;
    }
    ConcreteExpression arg = contextData.getArguments().get(0).getExpression();
    if (!(arg instanceof ConcreteNumberExpression num)) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "lit expects a numeric literal", arg));
      return null;
    }

    ArendRef valRef    = resolver.resolveName("Val");
    ArendRef litVRef   = resolver.resolveName("LitV");
    ArendRef litIntRef = resolver.resolveName("LitInt");
    if (valRef == null || litVRef == null || litIntRef == null) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "lit requires Val, LitV, LitInt in scope (\\import lang)",
          contextData.getReferenceExpression()));
      return null;
    }

    // Val (LitV (LitInt n))
    ConcreteExpression numLit = factory.number(num.getNumber());
    ConcreteExpression litInt = factory.app(factory.ref(litIntRef), factory.arg(numLit, true));
    ConcreteExpression litV   = factory.app(factory.ref(litVRef),   factory.arg(litInt, true));
    return factory.app(factory.ref(valRef), factory.arg(litV, true));
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        "lit: typechecker invoked unexpectedly", contextData.getReferenceExpression()));
    return null;
  }
}
