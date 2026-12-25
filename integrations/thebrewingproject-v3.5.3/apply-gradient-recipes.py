#!/usr/bin/env python3
"""Apply MiniMessage gradient examples to the bundled TBP 3.5.3 recipes."""

from pathlib import Path
import sys


def replace_once(path: Path, old: str, new: str) -> None:
    text = path.read_text(encoding="utf-8")
    count = text.count(old)
    if count != 1:
        raise SystemExit(
            f"Expected exactly one occurrence of {old!r} in {path}, found {count}. "
            "The upstream recipe file may have changed; refusing a blind edit."
        )
    path.write_text(text.replace(old, new, 1), encoding="utf-8")


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: apply-gradient-recipes.py <TheBrewingProject-source-root>")

    root = Path(sys.argv[1]).resolve()
    beer = root / "bukkit-impl/src/main/resources/recipes/alcoholic/beers/beer.yml"
    wine = root / "bukkit-impl/src/main/resources/recipes/alcoholic/wine.yml"

    replacements = [
        (
            beer,
            "name: Weak Beetroot Beer/Beetroot Beer/Exquisite Beetroot Beer",
            'name: "<gradient:#B97979:#D9A2A2>Weak Beetroot Beer</gradient>/<gradient:#A83F4F:#E35B6F>Beetroot Beer</gradient>/<gradient:#E8B58A:#FFE0B5>Exquisite Beetroot Beer</gradient>"',
        ),
        (
            beer,
            "name: Weak Puffer Pilsner/Puffer Pilsner/Puffer Pilsner",
            'name: "<gradient:#8CC8D8:#C8EAF0>Weak Puffer Pilsner</gradient>/<gradient:#63B4C9:#A5E4E8>Puffer Pilsner</gradient>/<gradient:#B8A7D9:#F1DAF4>Exquisite Puffer Pilsner</gradient>"',
        ),
        (
            beer,
            "potion-attributes.name: Skunky Beer/Beer/Fine Beer",
            'potion-attributes.name: "<gradient:#B77B45:#D5A36A>Skunky Beer</gradient>/<gradient:#E8B58A:#F3E2D4>Beer</gradient>/<gradient:#FFE0A6:#FFF1CF>Fine Beer</gradient>"',
        ),
        (
            beer,
            "potion-attributes.name: Skunky Wheatbeer/Wheatbeer/Fine Wheatbeer",
            'potion-attributes.name: "<gradient:#A77C46:#D2B27C>Skunky Wheatbeer</gradient>/<gradient:#E8C88F:#F3E2D4>Wheatbeer</gradient>/<gradient:#FFE2A9:#FFF4D8>Fine Wheatbeer</gradient>"',
        ),
        (
            wine,
            "name: Red Wine",
            'name: "<gradient:#9E3A70:#E8A6C6>Red Wine</gradient>"',
        ),
    ]

    for path, old, new in replacements:
        replace_once(path, old, new)

    print(f"Applied {len(replacements)} MiniMessage gradient recipe-name replacements.")


if __name__ == "__main__":
    main()
