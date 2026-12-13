#!/usr/bin/env python3
"""Verify field-help resources for every supported locale and stable worksheet order."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

base = Path("app/src/main/res")
locales = ["", "-ca", "-es", "-fr", "-de", "-pt", "-it", "-zh", "-hi", "-ar"]
def resource_shapes(directory):
    shapes = {}
    for filename in ("strings.xml", "field_help.xml"):
        for item in ET.parse(directory / filename).getroot():
            if item.tag not in ("string", "string-array"):
                continue
            key = item.tag, item.attrib["name"]
            assert key not in shapes, (directory, key, "duplicate key")
            entries = [item] if item.tag == "string" else item.findall("item")
            values = ["".join(entry.itertext()) for entry in entries]
            assert values and all(value.strip() for value in values), (directory, key, "empty")
            shapes[key] = [sorted(re.findall(r"%(?:[0-9]+\$)?[sdf]", value)) for value in values]
    return shapes

reference = resource_shapes(base / "values")
for locale in locales:
    directory = base / ("values" + locale)
    actual = resource_shapes(directory)
    assert actual.keys() == reference.keys(), (locale, actual.keys() ^ reference.keys())
    for key in reference:
        assert actual[key] == reference[key], (locale, key, "array size or format arguments")
    root = ET.parse(directory / "field_help.xml").getroot()
    arrays = {a.attrib["name"]: [x.text or "" for x in a.findall("item")] for a in root.findall("string-array")}
    for name, count in (("field_help_texts", 36), ("field_help_control_examples", 30), ("field_help_asset_examples", 12), ("field_choice_alternatives", 32), ("field_choice_more", 96)):
        assert len(arrays[name]) == count, (locale, name)
        assert all(x.strip() for x in arrays[name]), (locale, name, "empty")
    assert all(len(x.split("|")) == 2 and all(p.strip() for p in x.split("|")) for x in arrays["field_help_texts"]), locale
    editable = [0,1,2,3,4,5,7,8,9,12,13,15,16,19,20,21]
    for group, index in enumerate(editable):
        prior = arrays["field_choice_alternatives"][group*2:group*2+2]
        new = arrays["field_choice_more"][group*6:group*6+6]
        examples = ([arrays["field_help_texts"][index].split("|")[1]]
                    if index not in (3,4) else
                    arrays["field_help_asset_examples" if index == 3 else "field_help_control_examples"])
        for original in examples:
            values = [original] + prior + new
            assert len({v.strip().casefold() for v in values}) == 9, (locale, index, "duplicate")
            limit = {5:100,7:100,8:80,9:100,12:300,13:10,15:300,16:500,19:150,20:512,21:300}.get(index)
            if limit:
                assert all(len(v.encode("utf-16-le"))//2 <= limit for v in values), (locale, index, "length")
        if index == 13:
            from datetime import date
            for value in [examples[0]] + prior + new:
                date.fromisoformat(value)
    for name in ("field_choices_title", "field_choices_access", "field_choices_insert", "field_choices_warning", "field_choices_too_long"):
        assert root.find(f"string[@name='{name}']") is not None, (locale, name)
    strings = ET.parse(directory / "strings.xml").getroot()
    for name, count in (("controls", 30), ("asset_categories", 12)):
        a = strings.find(f"string-array[@name='{name}']")
        assert a is not None and len(a.findall("item")) == count, (locale, name)
print("Field help: 10 locales, 36 field types, 30 controls, 12 asset categories and nine unique choices per editable field validated.")
