#!/usr/bin/env python3
"""Links from a legacy file:line to the original file on the code host, pinned to a commit.

Every code citation in the wiki opens the file on GitHub or GitHub Enterprise:
    <base>/blob/<commit-sha>/<path in the repository>#L<n>        (or #L<a>-L<b>)

<base> is https://<host>/<owner>/<repo>. It comes from the git remote of the checkout that
holds the legacy tree (https://host/owner/repo.git, ssh://git@host:port/owner/repo.git and
git@host:owner/repo.git all work, on any hostname). <commit-sha> is that checkout's HEAD, so
links do not drift when the branch moves. Credentials in a remote URL are dropped, never shown.

modernize.config.json can override each part:
    "wiki": { "sourceBaseUrl": "https://github.example.com/owner/repo",   # when there is no usable remote
              "sourceRef":     "<commit sha>",                             # when the tree is not a git checkout
              "sourceRoot":    "path/of/the/legacy/tree/in/the/repo" }     # default: from git, else the repo root

There is no fallback to local files: if neither git nor the config gives a base URL and a
commit, SourceLinkError says what to set. Reads .git directly (Python 3 stdlib only, offline).

    python3 tools/source_links.py --config modernize.config.json     # prints what links will use
"""
import argparse
import json
import os
import re
import sys

SHA = re.compile(r"^[0-9a-f]{40}([0-9a-f]{24})?$")


class SourceLinkError(Exception):
    pass


def find_git(path):
    """(work tree root, git dir) of the checkout containing path, or (None, None)."""
    d = os.path.abspath(path)
    if os.path.isfile(d):
        d = os.path.dirname(d)
    while True:
        g = os.path.join(d, ".git")
        if os.path.isdir(g):
            return d, g
        if os.path.isfile(g):
            with open(g, encoding="utf-8") as f:
                line = f.read().strip()
            if line.startswith("gitdir:"):
                gd = line[len("gitdir:"):].strip()
                return d, os.path.normpath(os.path.join(d, gd))
        parent = os.path.dirname(d)
        if parent == d:
            return None, None
        d = parent


def common_dir(gitdir):
    p = os.path.join(gitdir, "commondir")
    if os.path.isfile(p):
        with open(p, encoding="utf-8") as f:
            return os.path.normpath(os.path.join(gitdir, f.read().strip()))
    return gitdir


def resolve_ref(gitdir, ref):
    for g in (gitdir, common_dir(gitdir)):
        p = os.path.join(g, *ref.split("/"))
        if os.path.isfile(p):
            with open(p, encoding="utf-8") as f:
                v = f.read().strip()
            return resolve_ref(gitdir, v[4:].strip()) if v.startswith("ref:") else v
    packed = os.path.join(common_dir(gitdir), "packed-refs")
    if os.path.isfile(packed):
        with open(packed, encoding="utf-8") as f:
            for line in f:
                parts = line.split()
                if len(parts) == 2 and parts[1] == ref and SHA.match(parts[0]):
                    return parts[0]
    return None


def head_sha(gitdir):
    p = os.path.join(gitdir, "HEAD")
    if not os.path.isfile(p):
        return None
    with open(p, encoding="utf-8") as f:
        v = f.read().strip()
    sha = resolve_ref(gitdir, v[4:].strip()) if v.startswith("ref:") else v
    return sha if sha and SHA.match(sha) else None


def remotes(gitdir):
    """{name: url} from the git config, in file order."""
    p = os.path.join(common_dir(gitdir), "config")
    out, cur = {}, None
    if not os.path.isfile(p):
        return out
    with open(p, encoding="utf-8") as f:
        for line in f:
            s = line.strip()
            m = re.match(r'^\[\s*remote\s+"([^"]+)"\s*\]$', s)
            if m:
                cur = m.group(1)
                continue
            if s.startswith("["):
                cur = None
                continue
            m = re.match(r"^url\s*=\s*(.+)$", s)
            if cur and m and cur not in out:
                out[cur] = m.group(1).strip()
    return out


def web_base(url):
    """https://host/owner/repo for a git remote URL (https, http, ssh or scp form); None otherwise."""
    if not url:
        return None
    u = url.strip()
    m = re.match(r"^(https?|ssh|git)://(?:[^@/]*@)?([^/:]+)(?::\d+)?/(.+?)/*$", u)
    if m:
        scheme, host, path = m.groups()
        web = "http" if scheme == "http" else "https"
    else:
        m = re.match(r"^(?:[^@/\s]+@)?([^:/\s]+):(?!//)(.+?)/*$", u)
        if not m or m.group(1) in ("file",):
            return None
        web, (host, path) = "https", m.groups()
    path = re.sub(r"\.git$", "", path.lstrip("/"))
    if path.count("/") < 1:
        return None
    return "%s://%s/%s" % (web, host, path)


def clean_base(url):
    """A configured base URL without credentials or a trailing slash."""
    return re.sub(r"^(https?://)[^/@]*@", r"\1", url.strip()).rstrip("/")


class SourceLinks:
    def __init__(self, legacy, base_url=None, ref=None, source_root=None):
        self.legacy = os.path.abspath(legacy)
        self.top, gitdir = find_git(self.legacy)
        derived = []
        base = clean_base(base_url) if base_url else None
        if not base and gitdir:
            rs = remotes(gitdir)
            name = "origin" if "origin" in rs else next(iter(rs), None)
            base = web_base(rs.get(name)) if name else None
            if base:
                derived.append("base URL from git remote %r" % name)
        sha = ref or (head_sha(gitdir) if gitdir else None)
        if sha and not ref:
            derived.append("commit from HEAD of %s" % self.top)
        missing = [w for w, v in (("base URL", base), ("commit", sha)) if not v]
        if missing:
            where = ("the git checkout at %s has %s" % (self.top, "no remote with a web URL" if not base else "no commit at HEAD")) \
                if gitdir else "%s is not inside a git checkout" % self.legacy
            raise SourceLinkError(
                "cannot link code citations to the code host (missing %s): %s. Set wiki.sourceBaseUrl "
                "(for example https://github.example.com/<owner>/<repo>)%s in modernize.config.json."
                % (" and ".join(missing), where, " and wiki.sourceRef (the commit SHA of the legacy tree)" if not sha else ""))
        self.base, self.ref = base, sha
        if source_root is not None:
            self.root_dir, self.prefix = self.legacy, source_root.strip("/")
        elif self.top:
            self.root_dir, self.prefix = self.top, ""
        else:
            self.root_dir, self.prefix = self.legacy, ""
        self.derived = derived

    def repo_path(self, abs_path):
        rel = os.path.relpath(os.path.abspath(abs_path), self.root_dir).replace(os.sep, "/")
        if rel.startswith("../"):
            return None
        return "/".join(p for p in (self.prefix, rel) if p)

    def url(self, abs_path, start, end=None):
        rel = self.repo_path(abs_path)
        if rel is None:
            return None
        anchor = "#L%d" % start + ("-L%d" % end if end and end != start else "")
        return "%s/blob/%s/%s%s" % (self.base, self.ref, "/".join(quote(p) for p in rel.split("/")), anchor)

    def describe(self):
        return {"base": self.base, "ref": self.ref, "pinned": bool(SHA.match(self.ref or "")),
                "root": self.root_dir, "prefix": self.prefix, "derived": self.derived}


def quote(part):
    return re.sub(r"[^A-Za-z0-9._~@$!&'()*+,;=:-]", lambda m: "".join("%%%02X" % b for b in m.group(0).encode()), part)


def from_config(cfg, root):
    w = cfg.get("wiki") or {}
    legacy = os.path.join(root, (cfg.get("paths") or {}).get("legacy", "legacy"))
    return SourceLinks(legacy, w.get("sourceBaseUrl"), w.get("sourceRef"), w.get("sourceRoot"))


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--config", default="modernize.config.json")
    a = ap.parse_args(argv)
    with open(a.config, encoding="utf-8") as f:
        cfg = json.load(f)
    try:
        links = from_config(cfg, os.path.dirname(os.path.abspath(a.config)))
    except SourceLinkError as e:
        print("FAIL: " + str(e))
        return 1
    d = links.describe()
    print("code links: %s/blob/%s/%s... (%s)" % (d["base"], d["ref"], d["prefix"] + "/" if d["prefix"] else "",
                                                ", ".join(d["derived"]) or "from modernize.config.json"))
    if not d["pinned"]:
        print("WARNING: wiki.sourceRef %r is not a commit SHA; links will move with it" % d["ref"])
    return 0


if __name__ == "__main__":
    sys.exit(main())
