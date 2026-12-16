"""Legacy selection output for existing CI callers."""

import argparse
import subprocess

from check_plan import (
    FULL_SOURCES, GROUP_TESTS, LOCAL_VERIFICATION_TOOLS, PACKAGE, SMOKE, SOURCE_GROUPS,
    build_plan, changed_paths,
)


def select(paths: list[str]) -> dict[str, str]:
    return build_plan(paths)["legacy_selection"]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", required=True)
    parser.add_argument("--head", default="HEAD")
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    try:
        result = select(changed_paths(args.base, args.head))
    except (OSError, subprocess.CalledProcessError, ValueError):
        result = select(["unresolved-change-set"])
    with open(args.output, "a", encoding="utf-8") as output:
        for key, value in result.items():
            output.write(f"{key}={value}\n")
    print(result)


if __name__ == "__main__":
    main()
