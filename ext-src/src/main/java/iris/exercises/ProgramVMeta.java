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
 * `programV (\lam x1 [x2 ...] => body)` →
 *   Val (LamV "x1" (Lam "x2" ... body[Var "xi"/xi] ...))
 *
 * Same as `program`, but wraps the *outermost* abstraction in `Val (LamV …)`
 * (the *value* form). This lets the result be β-applied directly — λref,conc
 * has no Lam→LamV reduction, so the Expr-level `Lam` produced by `program`
 * can't be applied via BetaS.
 *
 * Inner binders are emitted as plain `Lam` (since they're returned to the
 * caller, who normally re-wraps them in `Val (LamV …)` at call site if
 * needed).
 */
public class ProgramVMeta extends BaseMetaDefinition implements MetaResolver {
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
          "programV requires one argument (a lambda)", contextData.getReferenceExpression()));
      return null;
    }
    ConcreteExpression arg = contextData.getArguments().get(0).getExpression();

    ProgramTranslator.Refs refs = ProgramTranslator.collectRefs(resolver, contextData);
    if (refs == null) return null;

    // Extra refs for Val + LamV (the value-form wrapper).
    ArendRef valRef  = resolver.resolveName("Val");
    ArendRef lamVRef = resolver.resolveName("LamV");
    if (valRef == null || lamVRef == null) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "programV requires Val, LamV in scope (\\import lang)",
          contextData.getReferenceExpression()));
      return null;
    }

    ConcreteExpression resolvedLam = resolver.resolve(arg);
    if (!(resolvedLam instanceof ConcreteLamExpression rLam)) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "programV: argument is not a lambda", arg));
      return null;
    }

    List<String> binderNames = new ArrayList<>();
    for (ConcreteParameter param : rLam.getParameters()) {
      for (ArendRef ref : param.getRefList()) {
        binderNames.add(ref == null ? "_" : ref.getRefName());
      }
    }
    if (binderNames.isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "programV's lambda must have at least one parameter", arg));
      return null;
    }

    ConcreteExpression translatedBody = ProgramTranslator.translate(factory, rLam.getBody(), refs);
    ConcreteExpression rebuilt = factory.lam(rLam.getParameters(), translatedBody);

    // HOAS: (\lam x1 ... xN => body) (Var "x1") ... (Var "xN")
    List<ConcreteExpression> nameLits = new ArrayList<>(binderNames.size());
    ConcreteExpression bodyApp = rebuilt;
    for (String name : binderNames) {
      ConcreteExpression lit = factory.string(name);
      nameLits.add(lit);
      ConcreteExpression varCall = factory.app(factory.ref(refs.var), factory.arg(lit, true));
      bodyApp = factory.app(bodyApp, factory.arg(varCall, true));
    }

    // Wrap inner binders (index 1..N-1) with Lam, outermost with Val (LamV …).
    ConcreteExpression result = bodyApp;
    for (int i = binderNames.size() - 1; i >= 1; i--) {
      result = factory.app(factory.ref(refs.lam),
          factory.arg(nameLits.get(i), true),
          factory.arg(result, true));
    }
    // Outermost: Val (LamV "x1" <result>)
    ConcreteExpression lamVExpr = factory.app(factory.ref(lamVRef),
        factory.arg(nameLits.get(0), true),
        factory.arg(result, true));
    return factory.app(factory.ref(valRef), factory.arg(lamVExpr, true));
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        "programV: typechecker invoked unexpectedly", contextData.getReferenceExpression()));
    return null;
  }
}
