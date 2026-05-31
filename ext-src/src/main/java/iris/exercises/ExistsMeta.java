package iris.exercises;

import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.expr.ConcreteArgument;
import org.arend.ext.concrete.expr.ConcreteExpression;
import org.arend.ext.concrete.expr.ConcreteReferenceExpression;
import org.arend.ext.concrete.expr.ConcreteTypedExpression;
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

import java.util.Collections;
import java.util.List;

/**
 * `∃ (x1 : T1) (x2 : T2) ... (xN : TN) body` →
 *   exists T1 (\lam x1 => exists T2 (\lam x2 => ... exists TN (\lam xN => body)))
 *
 * Mirrors the calling convention of arend-lib's `∃` / `∀` (variadic, last arg
 * is the body, earlier args are typed binders), but emits BI quantifiers
 * (`exists` / `forall` from `interface.ard`) instead of TruncP/Sigma/Pi.
 *
 * Pure MetaResolver — no MetaDefinition / BaseMetaDefinition involvement.
 * Caller needs `\import interface` so `exists` / `forall` resolve.
 */
public class ExistsMeta extends BaseMetaDefinition implements MetaResolver {
  private final String quantName;
  public ExistsMeta() { this("exists"); }
  protected ExistsMeta(String quantName) { this.quantName = quantName; }

  @Override
  public @Nullable ConcreteExpression resolvePrefix(@NotNull ExpressionResolver resolver,
                                                    @NotNull ContextData contextData) {
    ConcreteFactory factory = contextData.getFactory();
    List<? extends ConcreteArgument> args = contextData.getArguments();
    if (args.isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          quantName + " requires at least one argument (the body)",
          contextData.getReferenceExpression()));
      return null;
    }

    ArendRef quantRef = resolver.resolveName(quantName);
    if (quantRef == null) {
      resolver.getErrorReporter().report(new TypecheckingError(
          quantName + " requires `" + quantName + "` in scope (\\import interface)",
          contextData.getReferenceExpression()));
      return null;
    }

    // Last arg = body; everything before it = typed binders `(x : T)`.
    ConcreteExpression result = args.get(args.size() - 1).getExpression();
    for (int i = args.size() - 2; i >= 0; i--) {
      ConcreteExpression argExpr = args.get(i).getExpression();
      if (!(argExpr instanceof ConcreteTypedExpression typed)) {
        resolver.getErrorReporter().report(new TypecheckingError(
            quantName + " binder #" + (i + 1) + " must be of form `(x : T)`", argExpr));
        return null;
      }
      ConcreteExpression typeExpr = typed.getType();
      ConcreteExpression nameExpr = typed.getExpression();
      if (!(nameExpr instanceof ConcreteReferenceExpression refExpr)) {
        resolver.getErrorReporter().report(new TypecheckingError(
            quantName + " binder #" + (i + 1) + ": expected a single name on the left of `:`",
            nameExpr));
        return null;
      }
      ArendRef binderRef = refExpr.getReferent();
      ConcreteExpression lam = factory.lam(
          Collections.singletonList(factory.param(true, binderRef)), result);
      result = factory.app(factory.ref(quantRef),
          factory.arg(typeExpr, true),
          factory.arg(lam, true));
    }
    return resolver.resolve(result);
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        quantName + ": typechecker invoked unexpectedly", contextData.getReferenceExpression()));
    return null;
  }
}
