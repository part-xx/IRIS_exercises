package iris.exercises;

import org.arend.ext.ArendExtension;
import org.arend.ext.DefinitionContributor;
import org.arend.ext.concrete.ConcreteFactory;
import org.arend.ext.concrete.definition.ConcreteMetaDefinition;
import org.arend.ext.module.ModulePath;
import org.arend.ext.reference.MetaRef;
import org.arend.ext.reference.Precedence;
import org.arend.ext.typechecking.MetaDefinition;
import org.arend.ext.typechecking.MetaResolver;
import org.arend.ext.typechecking.meta.DependencyMetaTypechecker;
import org.arend.ext.typechecking.meta.TrivialMetaTypechecker;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;

import static org.arend.ext.prettyprinting.doc.DocFactory.text;

@SuppressWarnings("unused")
public class IrisExtension implements ArendExtension {
  private ConcreteFactory factory;

  @Override
  public void setConcreteFactory(@NotNull ConcreteFactory factory) {
    this.factory = factory;
  }

  private ConcreteMetaDefinition makeDef(ModulePath modulePath, String name, MetaDefinition definition) {
    MetaResolver resolver = definition instanceof MetaResolver ? (MetaResolver) definition : null;
    MetaRef ref = factory.metaRef(
        factory.moduleRef(modulePath), name, Precedence.DEFAULT,
        null, null, resolver, new TrivialMetaTypechecker(definition));
    return factory.metaDef(ref, Collections.emptyList(), null);
  }

  /** Register a meta with a primary ASCII name and a unicode alias (e.g. "Exists" / "∃"). */
  private ConcreteMetaDefinition makeAliasedDef(ModulePath modulePath, String name, String alias,
                                                 MetaDefinition definition) {
    MetaResolver resolver = definition instanceof MetaResolver ? (MetaResolver) definition : null;
    MetaRef ref = factory.metaRef(
        factory.moduleRef(modulePath), name, Precedence.DEFAULT,
        alias, Precedence.DEFAULT, resolver, new TrivialMetaTypechecker(definition));
    return factory.metaDef(ref, Collections.emptyList(), null);
  }

  @Override
  public void declareDefinitions(@NotNull DefinitionContributor contributor) {
    ModulePath progMod = new ModulePath("Program");
    contributor.declare(text("Phase 1 sanity meta: identity passthrough."),
        makeDef(progMod, "progTest", new ProgTestMeta()));
    contributor.declare(text("Phase 3b: program (\\lam x1 ... xN => body) → nested Lam \"xi\" with HOAS substitution."),
        makeDef(progMod, "program", new ProgramMeta()));
    contributor.declare(text("Phase 3b: letP v (\\lam x => body) → App (Lam \"x\" body[Var \"x\"/x]) v."),
        makeDef(progMod, "letP", new LetPMeta()));
    contributor.declare(text("Phase 3b: caseP s (\\lam x => l) (\\lam y => r) → Case s (Lam \"x\" l[Var \"x\"/x]) (Lam \"y\" r[Var \"y\"/y])."),
        makeDef(progMod, "caseP", new CasePMeta()));
    contributor.declare(text("Phase 3c: lit n → Val (LitV (LitInt n)) for a numeric literal."),
        makeDef(progMod, "lit", new LitMeta()));
    contributor.declare(text("Phase 3h: recP (\\lam f x [...] => body) → Rec \"f\" \"x\" (Lam \"...\" body[Var \"name\"/binder])."),
        makeDef(progMod, "recP", new RecPMeta()));
    contributor.declare(text("Phase 3j: programV (\\lam x1 [...] => body) → Val (LamV \"x1\" (Lam ... body)) — value form so result can be β-applied."),
        makeDef(progMod, "programV", new ProgramVMeta()));
    contributor.declare(text("Phase 3k: progE expr — translate Arend \\let / \\case inside expr to HeapLang App+Lam / Case, no enclosing binder."),
        makeDef(progMod, "progE", new ProgEMeta()));

    // BI DSL: variadic Exists / Forall with typed-binder syntax (no \\lam).
    // Primary names are ASCII; ∃ / ∀ are aliases (mirrors arend-lib's pattern
    // where Arend's parser doesn't accept unicode-only primary identifiers).
    ModulePath biMod = new ModulePath("BIDsl");
    contributor.declare(text("BI exists: `∃ (x : T) ... body` → exists T (\\lam x => ... body)."),
        makeAliasedDef(biMod, "BIExists", "∃", new ExistsMeta()));
    contributor.declare(text("BI forall: `∀ (x : T) ... body` → forall T (\\lam x => ... body)."),
        makeAliasedDef(biMod, "BIForall", "∀", new ForallMeta()));

    // BI proof DSL: hide the (n, r, validN) boilerplate of uPred proofs +
    // auto-wrap inP on TruncP-truncated tuples and case patterns.
    // Uses DependencyMetaTypechecker so @Dependency-annotated ArendRef
    // fields (TruncP, inP) get resolved at library-load time.
    contributor.declare(text("bi-prove (\\lam hyp => body) → \\lam n r hv hyp => body — strips uPred boilerplate so the body just pattern-matches the BI assumption."),
        makeDef(biMod, "bi-prove", new BiProveMeta()));
    contributor.declare(text("bi-case (\\case s \\with { | (pat) => body }) → \\case s \\with { | inP (pat) => body } — wraps tuple patterns with the TruncP `inP` constructor."),
        makeDef(biMod, "bi-case", new BiCaseMeta()));
  }
}
