package iris.exercises;

import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.ConcreteParameter;
import org.arend.ext.concrete.expr.ConcreteExpression;
import org.arend.ext.concrete.expr.ConcreteLamExpression;
import org.arend.ext.concrete.expr.ConcreteReferenceExpression;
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
 * `recP <name> (\lam x [y z ...] => body)` →
 *   Rec "<name>" "x" (Lam "y" (Lam "z" ... body[Var "<name>"/<name>, Var "x"/x, ...]) ...)
 *
 * <name> is a bare identifier (a `ConcreteReferenceExpression`) whose textual
 * name is used as the recursive self-name in the HeapLang `Rec`. The body
 * uses the bare identifier for recursive calls — we introduce a local Arend
 * binder with the same name and HOAS-substitute it with `Var "<name>"`.
 *
 * Example:  recP inc (\lam l => ... inc @ l ...)  →  Rec "inc" "l" ...
 *
 * The body is walked exactly like `program` (delegated to ProgramTranslator).
 */
public class RecPMeta extends BaseMetaDefinition implements MetaResolver {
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
          "recP requires two arguments: a name and a lambda",
          contextData.getReferenceExpression()));
      return null;
    }
    ConcreteExpression nameArg = contextData.getArguments().get(0).getExpression();
    ConcreteExpression lamArg  = contextData.getArguments().get(1).getExpression();

    if (!(nameArg instanceof ConcreteReferenceExpression refExpr)) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "recP's first argument must be a bare identifier (the recursive name)",
          nameArg));
      return null;
    }
    String recName = refExpr.getReferent().getRefName();

    ProgramTranslator.Refs refs = ProgramTranslator.collectRefs(resolver, contextData);
    if (refs == null) return null;

    // Introduce a fresh local binder with the rec name, wrap the user's lambda
    // inside it, then resolve — so body references to <name> bind to localRecRef.
    ArendRef localRecRef = factory.local(recName);
    ConcreteExpression wrapped = factory.lam(
        Collections.singletonList(factory.param(true, localRecRef)),
        lamArg);
    ConcreteExpression resolved = resolver.resolve(wrapped);

    if (!(resolved instanceof ConcreteLamExpression outerLam)) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "recP: resolution didn't produce a lambda", nameArg));
      return null;
    }
    if (!(outerLam.getBody() instanceof ConcreteLamExpression innerLam)) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "recP's second argument must be a lambda \\lam x [...] => body", lamArg));
      return null;
    }

    List<String> paramNames = new ArrayList<>();
    for (ConcreteParameter param : innerLam.getParameters()) {
      for (ArendRef ref : param.getRefList()) {
        paramNames.add(ref == null ? "_" : ref.getRefName());
      }
    }
    if (paramNames.isEmpty()) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "recP's lambda must have at least one parameter", lamArg));
      return null;
    }

    // Walk the body — translate \let / \case into HeapLang form.
    ConcreteExpression translatedBody =
        ProgramTranslator.translate(factory, innerLam.getBody(), refs);
    ConcreteExpression rebuiltInner = factory.lam(innerLam.getParameters(), translatedBody);
    ConcreteExpression rebuiltOuter = factory.lam(outerLam.getParameters(), rebuiltInner);

    // HOAS: first apply Var "<recName>" to substitute the self-reference.
    ConcreteExpression recNameLit = factory.string(recName);
    ConcreteExpression varCallRec = factory.app(factory.ref(refs.var),
        factory.arg(recNameLit, true));
    ConcreteExpression bodyApp = factory.app(rebuiltOuter, factory.arg(varCallRec, true));

    // Then apply Var "name" for each parameter.
    List<ConcreteExpression> paramLits = new ArrayList<>(paramNames.size());
    for (String name : paramNames) {
      ConcreteExpression lit = factory.string(name);
      paramLits.add(lit);
      ConcreteExpression varCall = factory.app(factory.ref(refs.var), factory.arg(lit, true));
      bodyApp = factory.app(bodyApp, factory.arg(varCall, true));
    }

    // Wrap any param after the first with Lams (currying for HeapLang Rec's single-arg form).
    ConcreteExpression result = bodyApp;
    for (int i = paramNames.size() - 1; i >= 1; i--) {
      result = factory.app(factory.ref(refs.lam),
          factory.arg(paramLits.get(i), true),
          factory.arg(result, true));
    }
    // Outermost: Rec "<recName>" "<firstParamName>" <inner>
    return factory.app(factory.ref(refs.rec),
        factory.arg(recNameLit, true),
        factory.arg(paramLits.get(0), true),
        factory.arg(result, true));
  }

  @Override
  public @Nullable TypedExpression invokeMeta(@NotNull ExpressionTypechecker typechecker,
                                              @NotNull ContextData contextData) {
    typechecker.getErrorReporter().report(new TypecheckingError(
        "recP: typechecker invoked unexpectedly", contextData.getReferenceExpression()));
    return null;
  }
}
