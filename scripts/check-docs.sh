#!/usr/bin/env bash
#
# Verifica as regras mecânicas do second brain (docs/guides/second-brain.md).
#
# Uso: scripts/check-docs.sh [ref-base]
#   ref-base  referência de comparação; padrão: git merge-base HEAD main
#             (HEAD quando não existe a branch main).
#
# Saída: 0 sem falhas (avisos não reprovam), 1 com falhas, 2 erro de uso ou ambiente.
# Dependências: Bash, Git, grep, awk e utilitários básicos do sistema.

set -u -o pipefail
export LC_ALL=C

STATUS_FILE=docs/status.md
OPEN_DIR=docs/features/open
DELIVERED_DIR=docs/features/delivered
SCRIPT_PATH=scripts/check-docs.sh

die() {
    printf 'erro: %s\n' "$1" >&2
    exit 2
}

[ "$#" -le 1 ] || die "uso: $SCRIPT_PATH [ref-base]"

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P) || die "diretório do script inacessível"
root=$(git -C "$script_dir" rev-parse --show-toplevel 2>/dev/null) || die "o script precisa estar dentro de um repositório Git"

# Uma ref-base relativa (HEAD~1, nome de branch) não depende do diretório atual.
cd -- "$root" || die "raiz do repositório inacessível"

git rev-parse --verify --quiet 'HEAD^{commit}' >/dev/null || die "o repositório ainda não tem commits"

if [ "$#" -eq 1 ]; then
    base=$(git rev-parse --verify --quiet "$1^{commit}") || die "ref-base inválida: $1"
elif git rev-parse --verify --quiet 'refs/heads/main^{commit}' >/dev/null; then
    base=$(git merge-base HEAD refs/heads/main) || base=$(git rev-parse HEAD)
else
    base=$(git rev-parse HEAD)
fi
head_commit=$(git rev-parse HEAD)

tmp=$(mktemp -d) || die "não foi possível criar diretório temporário"
trap 'rm -rf -- "$tmp"' EXIT

failures=0
warnings=0

fail() {
    printf 'FALHA [%s] %s\n' "$1" "$2"
    failures=$((failures + 1))
}

warn() {
    printf 'AVISO [%s] %s\n' "$1" "$2"
    warnings=$((warnings + 1))
}

# ---------------------------------------------------------------------------
# Regra 1: documentos estáveis, specs e ADRs não registram andamento.
# ---------------------------------------------------------------------------

PROGRESS_MARKERS='etapas? +[0-9]+|\*\*implementad[oa]|\*\*estado atual|# *feito|# *pendente|\*\*pendente\*\*|[0-9]+ +(casos|testes)|tests run: *[0-9]+'
MIGRATION_NAME='V[0-9]+__[A-Za-z0-9_.-]*'
FEATURE_LINK='docs/features/|features/(open|delivered)/|features/[A-Za-z0-9_-]+\.md|\]\((\.\./)+features/?[)#]'

# report_matches <arquivo> <descrição> <opções do grep> <padrão>
report_matches() {
    local file=$1 what=$2 opts=$3 pattern=$4 hit
    while IFS= read -r hit; do
        fail 1 "$file:${hit%%:*}: $what: '${hit#*:}'"
    done < <(grep "$opts" -- "$pattern" "$file")
}

check_progress_markers() {
    local f
    {
        for f in AGENTS.md README.md docs/DOCUMENTACAO.md; do
            [ -f "$f" ] && printf '%s\0' "$f"
        done
        [ -d docs/specs ] && find docs/specs -type f -name '*.md' -print0 | sort -z
        [ -d docs/adr ] && find docs/adr -type f -name '*.md' -print0 | sort -z
    } >"$tmp/rule1"
    while IFS= read -r -d '' f; do
        report_matches "$f" "marcador de andamento" -noiE "$PROGRESS_MARKERS"
        case $f in
            docs/specs/*)
                report_matches "$f" "nome de migração em spec" -noE "$MIGRATION_NAME"
                report_matches "$f" "link para features/ em spec" -noE "$FEATURE_LINK"
                ;;
        esac
    done <"$tmp/rule1"
}

# ---------------------------------------------------------------------------
# Regra 2: registros entregues são congelados.
# ---------------------------------------------------------------------------

# is_note_append <versão antiga> <versão nova>
# Verdadeiro se a nova é igual à antiga ou só acrescenta, no fim, um trecho
# que começa por "## Nota de correção".
is_note_append() {
    local old=$1 new=$2 old_size new_size first
    old_size=$(($(wc -c <"$old")))
    new_size=$(($(wc -c <"$new")))
    [ "$new_size" -ge "$old_size" ] || return 1
    head -c "$old_size" -- "$new" >"$tmp/prefix"
    [ "$(git hash-object --no-filters "$old")" = "$(git hash-object --no-filters "$tmp/prefix")" ] || return 1
    [ "$new_size" -gt "$old_size" ] || return 0
    tail -c "+$((old_size + 1))" -- "$new" >"$tmp/suffix"
    # Sem quebra de linha no fim da versão antiga, o acréscimo precisa começar
    # em linha nova; senão a última linha congelada foi alterada.
    if [ "$old_size" -gt 0 ] && [ -n "$(tail -c 1 -- "$old")" ]; then
        grep -qE $'^\r?$' <<<"$(head -n 1 -- "$tmp/suffix")" || return 1
    fi
    first=$(grep -m 1 -vE '^[[:space:]]*$' "$tmp/suffix") || return 1
    case $first in
        '## Nota de correção'*) return 0 ;;
        *) return 1 ;;
    esac
}

# only_additions <versão antiga> <versão nova>: nenhuma linha antiga removida ou alterada.
only_additions() {
    local deleted
    deleted=$(git diff --no-index --numstat -- "$1" "$2" | awk 'NR == 1 { print $2 }')
    [ -z "$deleted" ] || [ "$deleted" = 0 ]
}

# Compara a árvore de trabalho com os registros presentes em um commit.
check_frozen_worktree() {
    local ref=$1 label=$2 path
    git ls-tree -r -z --name-only "$ref" -- "$DELIVERED_DIR" >"$tmp/frozen"
    while IFS= read -r -d '' path; do
        [ "${path##*/}" = .gitkeep ] && continue
        [ -n "${frozen_reported[$path]:-}" ] && continue
        if [ ! -f "$path" ]; then
            fail 2 "$path: registro entregue removido ou renomeado (em relação a $label)"
            frozen_reported[$path]=1
            continue
        fi
        git cat-file blob "$ref:$path" >"$tmp/old"
        if ! is_note_append "$tmp/old" "$path"; then
            fail 2 "$path: registro entregue modificado (em relação a $label); só é permitido acrescentar no fim uma seção '## Nota de correção'"
            frozen_reported[$path]=1
        fi
    done <"$tmp/frozen"
}

# check_frozen_commit <commit> <caminho>
check_frozen_commit() {
    local commit=$1 path=$2 parent short
    local -a parents=() having=()
    [ "${path##*/}" = .gitkeep ] && return 0
    read -r -a parents <<<"$(git rev-list --parents -n 1 "$commit")"
    parents=("${parents[@]:1}")
    for parent in ${parents[@]+"${parents[@]}"}; do
        git cat-file -e "$parent:$path" 2>/dev/null && having+=("$parent")
    done
    [ "${#having[@]}" -gt 0 ] || return 0
    short=$(git rev-parse --short "$commit")
    if ! git cat-file -e "$commit:$path" 2>/dev/null; then
        fail 2 "$path: registro entregue removido ou renomeado no commit $short"
        return 0
    fi
    git cat-file blob "$commit:$path" >"$tmp/new"
    if [ "${#parents[@]}" -le 1 ]; then
        git cat-file blob "${having[0]}:$path" >"$tmp/old"
        is_note_append "$tmp/old" "$tmp/new" ||
            fail 2 "$path: registro entregue modificado no commit $short"
        return 0
    fi
    # Merge: nenhum lado pode perder linhas, e o resultado precisa ser um
    # acréscimo de nota em relação a pelo menos um dos lados.
    local lost=0 appended=0
    for parent in "${having[@]}"; do
        git cat-file blob "$parent:$path" >"$tmp/old"
        only_additions "$tmp/old" "$tmp/new" || lost=1
        is_note_append "$tmp/old" "$tmp/new" && appended=1
    done
    if [ "$lost" -eq 1 ] || [ "$appended" -eq 0 ]; then
        fail 2 "$path: registro entregue modificado no merge $short"
    fi
    return 0
}

check_frozen_records() {
    local intro line commit=''
    local -A frozen_reported=() seen=()

    check_frozen_worktree "$base" "a base $(git rev-parse --short "$base")"
    [ "$base" = "$head_commit" ] || check_frozen_worktree "$head_commit" "HEAD"

    # Histórico desde o commit que introduziu este script: pega violações já
    # commitadas, mesmo quando a base não as enxerga.
    intro=$(git log --no-show-signature --no-renames --diff-filter=A --format=%H HEAD -- "$SCRIPT_PATH" | tail -n 1)
    [ -n "$intro" ] || return 0
    git -c core.quotePath=false log --no-show-signature -m --full-history --no-renames --diff-filter=MDT \
        --name-only --format='commit:%H' "$intro..HEAD" -- "$DELIVERED_DIR" >"$tmp/history"
    while IFS= read -r line; do
        case $line in
            '') ;;
            commit:*)
                commit=${line#commit:}
                commit=${commit%% *}
                ;;
            *)
                [ -n "${seen[$commit $line]:-}" ] && continue
                seen[$commit $line]=1
                check_frozen_commit "$commit" "$line"
                ;;
        esac
    done <"$tmp/history"
}

# ---------------------------------------------------------------------------
# Leitura de features e de tags.
# ---------------------------------------------------------------------------

# Estado declarado no cabeçalho (antes da primeira seção "## ").
header_state() {
    awk '
        { sub(/\r$/, "") }
        /^## / { exit }
        /^>[ \t]*Estado:/ {
            sub(/^>[ \t]*Estado:[ \t]*/, "")
            sub(/[ \t\\]+$/, "")
            print
            exit
        }
    ' "$1"
}

# state_matches <valor> <alternativas>: o estado pode ser seguido de data ou motivo.
state_matches() {
    local re="^($2)(\$|[[:space:]]*[(,;.]|[[:space:]]+(—|–|-|em [0-9]{4}-))"
    [[ $1 =~ $re ]]
}

# Emite, para um arquivo de feature, linhas separadas por TAB:
#   D <AC-nn|AV-nn> <manual 0|1>   critério ou cenário definido
#   R <slug.XX-nn>                 revogação declarada na linha de um AC
#   M <linha>                      parece definição, mas fora do formato
#   S <linha>                      "Revoga:" fora da linha de um AC (ignorado)
#   E                              existe a seção "## Evidências"
# Blocos de código, comentários HTML, a seção Evidências e tudo a partir de
# "## Nota de correção" não definem critérios.
parse_feature() {
    awk '
        function emit_revocations(s,    p, tok, len) {
            while ((p = index(s, "Revoga:")) > 0) {
                s = substr(s, p + 7)
                while (match(s, /^([ \t`*,;]| e )*[A-Za-z0-9_-]+\.(AC|AV)-[0-9]+/)) {
                    len = RLENGTH
                    tok = substr(s, 1, len)
                    match(tok, /[A-Za-z0-9_-]+\.(AC|AV)-[0-9]+$/)
                    print "R\t" substr(tok, RSTART)
                    s = substr(s, len + 1)
                }
            }
        }
        { sub(/\r$/, "") }
        /^[ \t]*(```|~~~)/ { fence = !fence; next }
        fence { next }
        {
            line = $0
            visible = ""
            while (line != "") {
                if (comment) {
                    p = index(line, "-->")
                    if (!p) { line = ""; break }
                    line = substr(line, p + 3)
                    comment = 0
                } else {
                    p = index(line, "<!--")
                    if (!p) { visible = visible line; line = ""; break }
                    visible = visible substr(line, 1, p - 1)
                    line = substr(line, p + 4)
                    comment = 1
                }
            }
            $0 = visible
        }
        note { next }
        /^## Nota de correção/ { note = 1; next }
        /^## / {
            evidence = ($0 ~ /^## Evidências([ \t].*)?$/)
            if (evidence) print "E"
            next
        }
        evidence { next }
        /^- \*\*AC-[0-9]+\*\*/ {
            match($0, /AC-[0-9]+/)
            id = substr($0, RSTART, RLENGTH)
            print "D\t" id "\t" (index($0, "manual:") ? 1 : 0)
            emit_revocations($0)
            next
        }
        /^\|[ \t]*AV-[0-9]+[ \t]*\|/ {
            match($0, /AV-[0-9]+/)
            id = substr($0, RSTART, RLENGTH)
            print "D\t" id "\t" (index($0, "manual:") ? 1 : 0)
            if (index($0, "Revoga:")) print "S\t" id
            next
        }
        /^[ \t]*([-*+]|\|)[ \t]*(\[[ xX]\][ \t]*)?\**(AC|AV)-[0-9]+/ { print "M\t" $0 }
        /Revoga:[ \t`]*[A-Za-z0-9_-]+\.(AC|AV)-[0-9]+/ { print "S\t" $0 }
    ' "$1"
}

# Remove comentários do código Java/Kotlin/TypeScript lido na entrada padrão,
# preservando strings simples: tag comentada ou citada em Javadoc não conta
# como teste.
strip_comments() {
    awk '
        {
            out = ""
            n = length($0)
            i = 1
            while (i <= n) {
                c = substr($0, i, 1)
                two = substr($0, i, 2)
                if (block) {
                    if (two == "*/") { block = 0; i += 2 } else i++
                } else if (text) {
                    if (substr($0, i, 3) == "\"\"\"") { text = 0; i += 3 }
                    else if (c == "\\") i += 2
                    else i++
                } else if (two == "//") {
                    break
                } else if (two == "/*") {
                    block = 1; i += 2
                } else if (substr($0, i, 3) == "\"\"\"") {
                    text = 1; i += 3
                } else if (c == "\"" || c == "\047") {
                    out = out c
                    i++
                    while (i <= n) {
                        d = substr($0, i, 1)
                        out = out d
                        i++
                        if (d == "\\") { out = out substr($0, i, 1); i++ }
                        else if (d == c) break
                    }
                } else {
                    out = out c
                    i++
                }
            }
            print out
        }
    '
}

# Lê código na entrada padrão e emite os IDs <slug>.(AC|AV)-nn presentes em @Tag.
extract_tags() {
    strip_comments |
        tr '\r\n' '  ' |
        grep -oE '@(org\.junit\.jupiter\.api\.)?Tag[[:space:]]*\([[:space:]]*(value[[:space:]]*=[[:space:]]*)?"[A-Za-z0-9_-]+\.(AC|AV)-[0-9]+"' |
        sed -e 's/^[^"]*"//' -e 's/"$//' |
        sort -u
}

declare -A tag_files=()      # slug.XX-nn -> arquivos de teste
declare -A defined=()        # slug.XX-nn -> 1 (open ou delivered)
declare -A delivered_ids=()  # slug.XX-nn -> 1 (somente delivered)
declare -A revoked_by=()     # slug.XX-nn -> registros entregues que revogam
declare -A revoked_open=()   # slug.XX-nn -> features abertas que revogam
declare -A parsed=()         # arquivo -> saída de parse_feature
declare -a open_files=() delivered_files=()

collect_tags() {
    local path id
    git ls-files -z --cached --others --exclude-standard -- ':(glob)apps/*/src/test/**' >"$tmp/tests"
    while IFS= read -r -d '' path; do
        case /$path in
            */target/*) continue ;;
        esac
        [ -f "$path" ] || continue
        grep -q 'Tag' -- "$path" || continue
        while IFS= read -r id; do
            tag_files[$id]="${tag_files[$id]:+${tag_files[$id]}, }$path"
        done < <(extract_tags <"$path")
    done <"$tmp/tests"
}

load_features() {
    local f slug kind rest id
    for f in "$OPEN_DIR"/*.md; do
        [ -f "$f" ] && open_files+=("$f")
    done
    for f in "$DELIVERED_DIR"/*.md; do
        [ -f "$f" ] && delivered_files+=("$f")
    done
    for f in ${open_files[@]+"${open_files[@]}"} ${delivered_files[@]+"${delivered_files[@]}"}; do
        slug=${f##*/}
        slug=${slug%.md}
        parsed[$f]=$(parse_feature "$f")
        while IFS=$'\t' read -r kind id rest; do
            case $kind in
                D)
                    defined[$slug.$id]=1
                    case $f in "$DELIVERED_DIR"/*) delivered_ids[$slug.$id]=1 ;; esac
                    ;;
                R)
                    # A revogação só vale quando vem de outro registro.
                    [ "${id%.*}" = "$slug" ] && continue
                    case $f in
                        "$DELIVERED_DIR"/*) revoked_by[$id]="${revoked_by[$id]:+${revoked_by[$id]}, }$slug" ;;
                        *) revoked_open[$id]="${revoked_open[$id]:+${revoked_open[$id]}, }$slug" ;;
                    esac
                    ;;
            esac
        done <<<"${parsed[$f]}"
    done
}

# ---------------------------------------------------------------------------
# Regra 3: pasta, cabeçalho e link no status.
# ---------------------------------------------------------------------------

# Conteúdo visível (sem comentários HTML) da seção "## Evidências".
evidence_section() {
    awk '
        { sub(/\r$/, "") }
        {
            line = $0; visible = ""
            while (line != "") {
                if (comment) {
                    p = index(line, "-->")
                    if (!p) { line = ""; break }
                    line = substr(line, p + 3); comment = 0
                } else {
                    p = index(line, "<!--")
                    if (!p) { visible = visible line; line = ""; break }
                    visible = visible substr(line, 1, p - 1)
                    line = substr(line, p + 4); comment = 1
                }
            }
        }
        visible ~ /^## / { inside = (visible ~ /^## Evidências([ \t].*)?$/); next }
        inside { print visible }
    ' "$1"
}

linked_in_status() {
    local target="features/open/$1.md"
    [ -f "$STATUS_FILE" ] || return 1
    grep -qF \
        -e "]($target)" -e "]($target#" -e "]($target " \
        -e "](./$target)" -e "](./$target#" -e "](./$target " \
        -e "]: $target" -e "]: ./$target" \
        -- "$STATUS_FILE"
}

check_folders() {
    local f slug state
    for f in ${open_files[@]+"${open_files[@]}"}; do
        slug=${f##*/}
        slug=${slug%.md}
        linked_in_status "$slug" ||
            fail 3 "$f: feature aberta sem link em $STATUS_FILE (esperado: features/open/$slug.md)"
        state=$(header_state "$f")
        state_matches "$state" 'proposta|pronta|em andamento|bloqueada' ||
            fail 3 "$f: estado '${state:-ausente}' incompatível com open/ (proposta, pronta, em andamento ou bloqueada)"
    done
    for f in ${delivered_files[@]+"${delivered_files[@]}"}; do
        state=$(header_state "$f")
        [[ $state =~ ^entregue.*[0-9]{4}-[0-9]{2}-[0-9]{2} ]] ||
            fail 3 "$f: estado '${state:-ausente}' incompatível com delivered/ (entregue em AAAA-MM-DD)"
        grep -qE '^## Retomada' -- "$f" &&
            fail 4 "$f: registro entregue ainda tem a seção '## Retomada'"
        evidence_section "$f" >"$tmp/evidence"
        grep -qE 'Tests run: *[1-9]' "$tmp/evidence" ||
            fail 4 "$f: Evidências sem resultado de execução ('Tests run: N', N maior que zero)"
        grep -qF 'Preencher na entrega' "$tmp/evidence" &&
            fail 4 "$f: Evidências ainda por preencher"
        report_matches "$f" "link para outra feature em registro entregue" -noE '\]\([^)]*features/|\]\([A-Za-z0-9_-]+\.md[)#]'
    done
    # Link do status para feature aberta que já não existe.
    if [ -f "$STATUS_FILE" ]; then
        while IFS= read -r slug; do
            [ -f "$OPEN_DIR/$slug.md" ] ||
                fail 3 "$STATUS_FILE: link para features/open/$slug.md, que não existe"
        done < <(grep -oE '\]\((\./)?features/open/[A-Za-z0-9_-]+\.md' "$STATUS_FILE" | sed -E 's#.*/##; s#\.md$##' | sort -u)
    fi
    for f in docs/adr/*.md; do
        [ -f "$f" ] && report_matches "$f" "link para features/ em ADR" -noE '\]\([^)]*features/'
    done
}

# Avisos de forma: definições que o script não consegue ler e revogações ignoradas.
check_format() {
    local f kind rest
    for f in ${open_files[@]+"${open_files[@]}"} ${delivered_files[@]+"${delivered_files[@]}"}; do
        while IFS=$'\t' read -r kind rest; do
            case $kind in
                M) warn formato "$f: linha parece definir AC/AV fora do formato e foi ignorada: '$rest'" ;;
                S) warn formato "$f: 'Revoga:' só vale na linha de um AC ('- **AC-nn** ...'); ignorado em: '$rest'" ;;
            esac
        done <<<"${parsed[$f]}"
    done
}

# ---------------------------------------------------------------------------
# Regra 4: registro entregue tem evidências e os testes continuam existindo.
# ---------------------------------------------------------------------------

check_delivered_proof() {
    local f slug kind id manual full count has_evidence
    for f in ${delivered_files[@]+"${delivered_files[@]}"}; do
        slug=${f##*/}
        slug=${slug%.md}
        count=0
        has_evidence=0
        while IFS=$'\t' read -r kind id manual; do
            case $kind in
                E) has_evidence=1 ;;
                D)
                    count=$((count + 1))
                    full="$slug.$id"
                    [ "$manual" = 1 ] && continue
                    [ -n "${tag_files[$full]:-}" ] && continue
                    [ -n "${revoked_by[$full]:-}" ] && continue
                    if [ -n "${revoked_open[$full]:-}" ]; then
                        warn 4 "$f: $full sem @Tag; revogação ainda só em open/ (${revoked_open[$full]}), vira falha se a feature não for entregue"
                    else
                        fail 4 "$f: $full sem @Tag(\"$full\") em apps/*/src/test, sem 'manual:' e sem 'Revoga:' em outro registro"
                    fi
                    ;;
            esac
        done <<<"${parsed[$f]}"
        [ "$has_evidence" -eq 1 ] || fail 4 "$f: registro entregue sem seção '## Evidências'"
        [ "$count" -gt 0 ] || fail 4 "$f: nenhum critério no formato '- **AC-nn** ...'"
    done
    for full in "${!revoked_by[@]}"; do
        [ -n "${delivered_ids[$full]:-}" ] ||
            warn 4 "'Revoga: $full' (em ${revoked_by[$full]}) não aponta para um ID definido em delivered/"
    done
}

# ---------------------------------------------------------------------------
# Regra 5: nenhuma tag órfã.
# ---------------------------------------------------------------------------

check_orphan_tags() {
    local id slug
    [ "${#tag_files[@]}" -gt 0 ] || return 0
    while IFS= read -r id; do
        slug=${id%.*}
        if [ ! -f "$OPEN_DIR/$slug.md" ] && [ ! -f "$DELIVERED_DIR/$slug.md" ]; then
            fail 5 "tag órfã @Tag(\"$id\"): não existe '$slug' em open/ nem em delivered/ (${tag_files[$id]})"
        elif [ -z "${defined[$id]:-}" ]; then
            warn 5 "@Tag(\"$id\") não corresponde a um ID definido na feature '$slug' (${tag_files[$id]})"
        fi
    done < <(printf '%s\n' "${!tag_files[@]}" | sort)
}

# ---------------------------------------------------------------------------
# Regra 6: versões Flyway e números de ADR únicos.
# ---------------------------------------------------------------------------

check_unique_numbers() {
    local path name app version number part
    local -A flyway=() adr=()
    local -a parts=()

    git ls-files -z --cached --others --exclude-standard -- ':(glob)apps/*/src/main/**/db/migration/**' >"$tmp/migrations"
    while IFS= read -r -d '' path; do
        [ -f "$path" ] || continue
        name=${path##*/}
        [[ $name =~ ^V([0-9]+([._][0-9]+)*)__.*\.(sql|java|kt)$ ]] || continue
        # Para o Flyway, 4, 04, 4.0 e 4_0 são a mesma versão.
        IFS=. read -r -a parts <<<"${BASH_REMATCH[1]//_/.}"
        version=''
        for part in "${parts[@]}"; do
            part=${part#"${part%%[!0]*}"}
            version="${version:+$version.}${part:-0}"
        done
        while [[ $version == *.0 ]]; do version=${version%.0}; done
        app=${path#apps/}
        app=${app%%/*}
        if [ -n "${flyway[$app:$version]:-}" ]; then
            fail 6 "versão Flyway $version duplicada em apps/$app: ${flyway[$app:$version]} e $path"
        else
            flyway[$app:$version]=$path
        fi
    done <"$tmp/migrations"

    for path in docs/adr/ADR-*.md; do
        [ -f "$path" ] || continue
        [[ ${path##*/} =~ ^ADR-([0-9]+) ]] || continue
        number=$((10#${BASH_REMATCH[1]}))
        if [ -n "${adr[$number]:-}" ]; then
            fail 6 "número de ADR $number duplicado: ${adr[$number]} e $path"
        else
            adr[$number]=$path
        fi
    done
}

# ---------------------------------------------------------------------------
# Avisos: mudanças que pedem justificativa.
# ---------------------------------------------------------------------------

changed_since_base() {
    git diff -z --name-only --no-renames "$base" -- "$@"
    git ls-files -z --others --exclude-standard -- "$@"
}

warn_protected_changes() {
    local path
    changed_since_base docs/specs docs/adr docs/guides docs/features/FEATURE_TEMPLATE.md \
        docs/DOCUMENTACAO.md AGENTS.md README.md infra/compose/README.md "$SCRIPT_PATH" |
        sort -zu >"$tmp/protected"
    while IFS= read -r -d '' path; do
        case $path in
            docs/specs/*) warn contrato "$path mudou: informe o motivo (qual mudança de contrato aprovada?)" ;;
            docs/adr/*) warn adr "$path mudou: informe o motivo (ADR novo, linha Status ou nota de correção; ADR aceito não é reescrito)" ;;
            *) warn estável "$path mudou: informe o motivo (processo, produto ou infra)" ;;
        esac
    done <"$tmp/protected"
}

warn_delivered_tests_changed() {
    local path id slug tags
    git diff -z --name-only --no-renames --diff-filter=MDT "$base" -- ':(glob)apps/*/src/test/**' >"$tmp/changed-tests"
    while IFS= read -r -d '' path; do
        case /$path in
            */target/*) continue ;;
        esac
        tags=''
        while IFS= read -r id; do
            [ -n "$id" ] || continue
            slug=${id%.*}
            [ -f "$DELIVERED_DIR/$slug.md" ] && tags="${tags:+$tags, }$id"
        done < <(
            {
                git cat-file blob "$base:$path" 2>/dev/null | extract_tags
                [ -f "$path" ] && extract_tags <"$path"
            } | sort -u
        )
        [ -n "$tags" ] && [ -f "$path" ] && grep -qE '@Disabled' -- "$path" &&
            warn teste "$path tem @Disabled e tag de registro entregue ($tags): teste desligado não prova entrega"
        [ -z "$tags" ] ||
            warn teste "$path alterado e tem tag de registro entregue ($tags): asserção que muda de sentido exige tag nova e 'Revoga:'"
    done <"$tmp/changed-tests"
}

# ---------------------------------------------------------------------------

check_progress_markers
check_frozen_records
collect_tags
load_features
check_folders
check_format
check_delivered_proof
check_orphan_tags
check_unique_numbers
warn_protected_changes
warn_delivered_tests_changed

printf 'check-docs: base %s; %d falha(s), %d aviso(s).\n' \
    "$(git rev-parse --short "$base")" "$failures" "$warnings"
[ "$failures" -eq 0 ]
