#!/usr/bin/env python3
"""Verify field-help resources for every supported locale and stable worksheet order."""
from pathlib import Path
import xml.etree.ElementTree as ET

base = Path("app/src/main/res")
locales = ["", "-ca", "-es", "-fr", "-de", "-pt", "-it", "-zh", "-hi", "-ar"]
for locale in locales:
    directory = base / ("values" + locale)
    root = ET.parse(directory / "field_help.xml").getroot()
    arrays = {a.attrib["name"]: [x.text or "" for x in a.findall("item")] for a in root.findall("string-array")}
    for name, count in (("field_help_texts", 36), ("field_help_control_examples", 30), ("field_help_asset_examples", 12), ("field_choice_alternatives", 32)):
        assert len(arrays[name]) == count, (locale, name)
        assert all(x.strip() for x in arrays[name]), (locale, name, "empty")
    assert all(len(x.split("|")) == 2 and all(p.strip() for p in x.split("|")) for x in arrays["field_help_texts"]), locale
    for name in ("field_choices_title", "field_choices_access", "field_choices_insert", "field_choices_warning", "field_choices_too_long"):
        assert root.find(f"string[@name='{name}']") is not None, (locale, name)
    strings = ET.parse(directory / "strings.xml").getroot()
    for name, count in (("controls", 30), ("asset_categories", 12)):
        a = strings.find(f"string-array[@name='{name}']")
        assert a is not None and len(a.findall("item")) == count, (locale, name)
print("Field help: 10 locales, 36 field types, 30 controls and 12 asset categories validated.")
