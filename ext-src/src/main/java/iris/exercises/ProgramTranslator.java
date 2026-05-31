package iris.exercises;

import org.arend.ext.concrete.ConcreteClause;
import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.ConcreteLetClause;
import org.arend.ext.concrete.expr.ConcreteAppExpression;
import org.arend.ext.concrete.expr.ConcreteArgument;
import org.arend.ext.concrete.expr.ConcreteCaseExpression;
import org.arend.ext.concrete.expr.ConcreteExpression;
import org.arend.ext.concrete.expr.ConcreteLamExpression;
import org.arend.ext.concrete.expr.ConcreteLetExpression;
import org.arend.ext.concrete.pattern.ConcretePattern;
import org.arend.ext.concrete.pattern.ConcreteReferencePattern;
import org.arend.ext.error.TypecheckingError;
import org.arend.ext.reference.ArendRef;
import org.arend.ext.reference.ExpressionResolver;
import org.arend.ext.typechecking.ContextData;
import org.arend.term.concrete.Concrete;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Shared body-translator used by ProgramMeta and RecPMeta.
 *
 * Walks a resolved concrete expression, rewriting Arend's `\let` and `\case`
 * into HeapLang `App (Lam …) …` and `Case …` forms respectively. All other
 * concrete-expression shapes (App, Lam, references, numbers, …) pass through.
 */
public final class ProgramTranslator {
  private ProgramTranslator() {}

  /** Bundle of refs into HeapLang constructors. */
  public static final class Refs {
    public final ArendRef lam, var, app, kase, rec;
    public Refs(ArendRef lam, ArendRef var, ArendRef app, ArendRef kase, ArendRef rec) {
      this.lam = lam; this.var = var; this.app = app; this.kase = kase; this.rec = rec;
    }
  }

  /** Look up Lam/Var/App/Case/Rec in the caller's scope; report and return null on failure. */
  public static @Nullable Refs collectRefs(@NotNull ExpressionResolver resolver,
                                           @NotNull ContextData contextData) {
    ArendRef lam  = resolver.resolveName("Lam");
    ArendRef var  = resolver.resolveName("Var");
    ArendRef app  = resolver.resolveName("App");
    ArendRef kase = resolver.resolveName("Case");
    ArendRef rec  = resolver.resolveName("Rec");
    if (lam == null || var == null || app == null || kase == null || rec == null) {
      resolver.getErrorReporter().report(new TypecheckingError(
          "program/recP require Lam, Var, App, Case, Rec in scope (\\import lang)",
          contextData.getReferenceExpression()));
      return null;
    }
    return new Refs(lam, var, app, kase, rec);
  }

  public static ConcreteExpression translate(ConcreteFactory factory,
                                              ConcreteExpression e, Refs refs) {
    if (e instanceof ConcreteLetExpression let) {
      return translateLet(factory, let, refs);
    }
    if (e instanceof ConcreteCaseExpression cse) {
      return translateCase(factory, cse, e, refs);
    }
    if (e instanceof ConcreteAppExpression app) {
      ConcreteExpression newFn = translate(factory, app.getFunction(), refs);
      List<ConcreteArgument> newArgs = new ArrayList<>(app.getArguments().size());
      boolean changed = newFn != app.getFunction();
      for (ConcreteArgument arg : app.getArguments()) {
        ConcreteExpression newArgExpr = translate(factory, arg.getExpression(), refs);
        if (newArgExpr != arg.getExpression()) changed = true;
        newArgs.add(factory.arg(newArgExpr, arg.isExplicit()));
      }
      return changed ? factory.app(newFn, newArgs) : e;
    }
    if (e instanceof ConcreteLamExpression innerLam) {
      ConcreteExpression newBody = translate(factory, innerLam.getBody(), refs);
      return newBody == innerLam.getBody() ? e : factory.lam(innerLam.getParameters(), newBody);
    }
    return e;
  }

  private static ConcreteExpression translateLet(ConcreteFactory factory,
                                                  ConcreteLetExpression let, Refs refs) {
    ConcreteExpression body = translate(factory, let.getExpression(), refs);
    List<? extends ConcreteLetClause> clauses = let.getClauses();

    for (int i = clauses.size() - 1; i >= 0; i--) {
      ConcreteLetClause clause = clauses.get(i);
      if (!(clause instanceof Concrete.LetClause internalClause)) return let;
      Concrete.Pattern pattern = internalClause.getPattern();
      if (!(pattern instanceof ConcreteReferencePattern refPat)) return let;
      ArendRef xRef = refPat.getRef();
      if (xRef == null) return let;
      ConcreteExpression value = internalClause.getTerm();
      if (value == null) return let;

      String name = xRef.getRefName();
      ConcreteExpression translatedValue = translate(factory, value, refs);

      ConcreteExpression freshLam = factory.lam(
          Collections.singletonList(factory.param(true, xRef)), body);
      ConcreteExpression nameLit = factory.string(name);
      ConcreteExpression varCall = factory.app(factory.ref(refs.var), factory.arg(nameLit, true));
      ConcreteExpression bodyApp = factory.app(freshLam, factory.arg(varCall, true));

      ConcreteExpression lamExpr = factory.app(factory.ref(refs.lam),
          factory.arg(nameLit, true), factory.arg(bodyApp, true));
      body = factory.app(factory.ref(refs.app),
          factory.arg(lamExpr, true), factory.arg(translatedValue, true));
    }
    return body;
  }

  private static ConcreteExpression translateCase(ConcreteFactory factory,
                                                   ConcreteCaseExpression cse,
                                                   ConcreteExpression original, Refs refs) {
    if (cse.getArguments().size() != 1) return original;
    List<? extends ConcreteClause> clauses = cse.getClauses();
    if (clauses.size() != 2) return original;

    ConcreteExpression leftLam  = buildClauseLam(factory, clauses.get(0), refs);
    if (leftLam == null) return original;
    ConcreteExpression rightLam = buildClauseLam(factory, clauses.get(1), refs);
    if (rightLam == null) return original;

    ConcreteExpression scrut = translate(factory,
        cse.getArguments().get(0).getExpression(), refs);
    return factory.app(factory.ref(refs.kase),
        factory.arg(scrut, true),
        factory.arg(leftLam, true),
        factory.arg(rightLam, true));
  }

  private static @Nullable ConcreteExpression buildClauseLam(ConcreteFactory factory,
                                                              ConcreteClause clause, Refs refs) {
    List<? extends ConcretePattern> patterns = clause.getPatterns();
    if (patterns.size() != 1) return null;
    if (!(patterns.get(0) instanceof ConcreteReferencePattern refPat)) return null;
    ConcreteExpression body = clause.getExpression();
    if (body == null) return null;

    ArendRef binderRef = refPat.getRef();
    boolean isAnon = binderRef == null;
    if (isAnon) binderRef = factory.local("_");
    String binderName = isAnon ? "_" : binderRef.getRefName();

    ConcreteExpression translatedBody = translate(factory, body, refs);
    ConcreteExpression freshLam = factory.lam(
        Collections.singletonList(factory.param(true, binderRef)), translatedBody);
    ConcreteExpression nameLit = factory.string(binderName);
    ConcreteExpression varCall = factory.app(factory.ref(refs.var), factory.arg(nameLit, true));
    ConcreteExpression bodyApp = factory.app(freshLam, factory.arg(varCall, true));
    return factory.app(factory.ref(refs.lam),
        factory.arg(nameLit, true), factory.arg(bodyApp, true));
  }
}
