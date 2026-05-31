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

import java.util.List;

/**
 * `letP value (\lam x => body)` →
 *   App (Lam "x" body[Var "x"/x]) value
 *
 * Same HOAS trick as ProgramMeta — extracts the binder name from the user's
 * lambda, substitutes `Var "x"` for `x` in body via β-reduction.
 *
 * Caller needs `\import lang` so App, Lam, Var resolve.
 */
public class LetPMeta extends BaseMetaDefinition implements MetaResolver {
  @Override
  public boolean @Nullable [] argumentExplicitness() {
    return new boolean[] { true, true };
  }

  @Override
  public @Nullable ConcreteExpression resolvePrefix(@NotNull ExpressionResolver resolver,
                                                    @NotNull ContextData contextData) {
    ConcreteFactory factory = contextData.getFactory();
    if (contextData.getArguments().size() < 2) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "letP requires two arguments: a value and a body lambda",
          contextData.getReferenceExpression()));
      return null;
    }
    ConcreteExpression valueArg = contextData.getArguments().get(0).getExpression();
    ConcreteExpression bodyArg = contextData.getArguments().get(1).getExpression();

    ArendRef lamRef = resolver.resolveName("Lam");
    ArendRef varRef = resolver.resolveName("Var");
    ArendRef appRef = resolver.resolveName("App");
    if (lamRef == null || varRef == null || appRef == null) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "letP requires Lam, Var, App in scope (\\import lang)",
          contextData.getReferenceExpression()));
      return null;
    }

    if (!(bodyArg instanceof ConcreteLamExpression lam) || lam.getParameters().isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "letP's body must be a lambda with at least one parameter", bodyArg));
      return null;
    }
    List<? extends ConcreteParameter> params = lam.getParameters();
    if (params.size() != 1 || params.get(0).getRefList().size() != 1) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "letP supports a single-binder lambda only", bodyArg));
      return null;
    }
    ArendRef paramRef = params.get(0).getRefList().get(0);
    String binderName = paramRef == null ? "_" : paramRef.getRefName();

    ConcreteExpression resolvedValue = resolver.resolve(valueArg);
    ConcreteExpression resolvedBody = resolver.resolve(bodyArg);

    // body[Var "x"/x] via β:  (\lam x => body) (Var "x")
    ConcreteExpression nameLit = factory.string(binderName);
    ConcreteExpression varCall = factory.app(factory.ref(varRef), factory.arg(nameLit, true));
    ConcreteExpression bodyApp = factory.app(resolvedBody, factory.arg(varCall, true));

    // App (Lam "x" bodyApp) value
    ConcreteExpression lamExpr = factory.app(factory.ref(lamRef),
        factory.arg(nameLit, true), factory.arg(bodyApp, true));
    return factory.app(factory.ref(appRef),
        factory.arg(lamExpr, true), factory.arg(resolvedValue, true));
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        "letP: typechecker invoked unexpectedly",
        contextData.getReferenceExpression()));
    return null;
  }
}
