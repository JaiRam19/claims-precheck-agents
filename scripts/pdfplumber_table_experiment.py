"""
Experiment: extract tables, with their headings or description, from a policy PDF with pdfplumber.
Cells are printed as extracted (no cleaning).

For every table it prints:
  Main heading  : the entry heading, e.g. "CPT 73560: X-ray knee, 1 or 2 views"
  Table heading : the section heading just above the table, e.g. "Related codes in the same category"
  Description   : only if the table has no table heading: the paragraph directly above it
                  (nothing is printed when there is none)

Tables that continue on the next page are handled as ONE table: the header row that is repeated
on the next page is dropped, and the heading and description come from where the table started.
Running the script on either page of such a table prints the whole table and "Pages: 117-118".

Headings are found by FONT, not by position:
  15 pt bold   = main heading,   11.5 pt bold = section (table) heading.

Install once:   pip install pdfplumber
Run (from the project root):
    python scripts/pdfplumber_table_experiment.py
    python scripts/pdfplumber_table_experiment.py <pdf> <page>
"""
import sys
import pdfplumber

DEFAULT_PDF = "src/main/resources/policies/03_Procedure_Coverage_Guide_2026.pdf"
DEFAULT_PAGE = 61          # 1-based page number
MAIN_SIZE = 14             # >= this and bold: main heading
SECTION_SIZE = 11          # >= this and bold: section heading
BODY_MIN, BODY_MAX = 9, 10.5   # font size range of normal paragraphs


def norm_row(row):
    return [" ".join((c or "").split()) for c in row]


def heading_lines(page, above=None):
    """[(top, size, text)] of heading-style lines (bold, >= 11 pt) in reading order.
    If 'above' is given, only lines above that y position."""
    words = page.extract_words(extra_attrs=["size", "fontname"])
    heads = [w for w in words
             if "Bold" in w["fontname"] and w["size"] >= SECTION_SIZE
             and (above is None or w["top"] < above)]
    lines = {}
    for w in heads:
        lines.setdefault((round(w["top"]), round(w["size"], 1)), []).append(w)
    out = []
    for (top, size), ws in sorted(lines.items()):
        ws.sort(key=lambda w: w["x0"])
        text = " ".join(w["text"] for w in ws)
        # a long heading wraps onto a second line: same size, right below the previous line
        if out and out[-1][1] == size and top - out[-1][0] <= size * 1.8:
            out[-1] = (out[-1][0], size, out[-1][2] + " " + text)
            out[-1] = (top, size, out[-1][2])   # keep the position of the last line
        else:
            out.append((top, size, text))
    return out


def find_headings(pdf, page_index, table_top):
    """(main heading, section heading) of the table that starts at table_top on this page.
    Looks back through earlier pages until a main heading is found."""
    lines = heading_lines(pdf.pages[page_index], above=table_top)
    idx = page_index
    while not any(l[1] >= MAIN_SIZE for l in lines) and idx > 0:
        idx -= 1
        lines = heading_lines(pdf.pages[idx]) + lines
    main, section = "", ""
    for top, size, text in lines:
        if size >= MAIN_SIZE:
            main, section = text, ""
        else:
            section = text
    return main, section


def find_description(page, table_top):
    """The paragraph directly above the table (body text, not bold, not a bullet list).
    Returns "" when a heading, a bullet list or another table is directly above instead."""
    words = page.extract_words(extra_attrs=["size", "fontname"])
    bullet_tops = [w["top"] for w in words if w["text"] == "(cid:127)"]
    body = [w for w in words if w["bottom"] <= table_top + 1
            and BODY_MIN <= w["size"] <= BODY_MAX and "Bold" not in w["fontname"]]
    lines = {}
    for w in body:
        lines.setdefault(round(w["top"]), []).append(w)
    para, last_top = [], None
    for top in sorted(lines, reverse=True):          # nearest to the table first
        ws = sorted(lines[top], key=lambda w: w["x0"])
        bottom = max(w["bottom"] for w in ws)
        is_bullet = any(abs(top - bt) < 6 for bt in bullet_tops)
        if last_top is None:
            if is_bullet or table_top - bottom > 30:
                break
        elif is_bullet or last_top - bottom > 6:      # gap: the paragraph ended
            break
        para.insert(0, " ".join(w["text"] for w in ws))
        last_top = top
    return " ".join(para)


def is_continuation(pdf, page_index):
    """True when the first table on this page continues the last table of the previous page:
    nothing above it on this page, nothing below the previous table on its page (except the
    footer), and the same header row (repeated at the top of the new page)."""
    if page_index == 0:
        return False
    page, prev = pdf.pages[page_index], pdf.pages[page_index - 1]
    tables, prev_tables = page.find_tables(), prev.find_tables()
    if not tables or not prev_tables:
        return False
    first, last = tables[0], prev_tables[-1]
    above = [w for w in page.extract_words(extra_attrs=["size"])
             if w["top"] < first.bbox[1] - 1 and w["size"] >= 8.5]
    below = [w for w in prev.extract_words(extra_attrs=["size"])
             if w["top"] > last.bbox[3] and w["size"] >= 8.5]
    if above or below:
        return False
    return norm_row(first.extract()[0]) == norm_row(last.extract()[0])


def start_of(pdf, page_index, table_index):
    """Walk back to the page and table where this (possibly continued) table starts."""
    while table_index == 0 and is_continuation(pdf, page_index):
        page_index -= 1
        table_index = len(pdf.pages[page_index].find_tables()) - 1
    return page_index, table_index


def merged_table(pdf, start_page, start_index):
    """All rows of the table starting here, joined across pages. Returns (rows, last_page_index)."""
    rows = pdf.pages[start_page].find_tables()[start_index].extract()
    page_index = start_page
    last_on_page = start_index == len(pdf.pages[start_page].find_tables()) - 1
    while last_on_page and page_index + 1 < len(pdf.pages) and is_continuation(pdf, page_index + 1):
        page_index += 1
        next_tables = pdf.pages[page_index].find_tables()
        rows += next_tables[0].extract()[1:]          # drop the repeated header row
        last_on_page = len(next_tables) == 1
    return rows, page_index


def main():
    pdf_path = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_PDF
    page_number = int(sys.argv[2]) if len(sys.argv) > 2 else DEFAULT_PAGE

    with pdfplumber.open(pdf_path) as pdf:
        page_index = page_number - 1
        tables = pdf.pages[page_index].find_tables()
        print(f"Tables found on page {page_number}: {len(tables)}")

        for t_index in range(len(tables)):
            s_page, s_index = start_of(pdf, page_index, t_index)
            start_table = pdf.pages[s_page].find_tables()[s_index]
            top = start_table.bbox[1]
            rows, e_page = merged_table(pdf, s_page, s_index)

            print(f"--- Table {t_index + 1} ---")
            if e_page == s_page:
                print("Page         :", s_page + 1)
            else:
                print("Pages        :", f"{s_page + 1}-{e_page + 1}")
            main_h, section_h = find_headings(pdf, s_page, top)
            print("Main heading :", main_h)
            if section_h:
                print("Table heading:", section_h)
            else:
                description = find_description(pdf.pages[s_page], top)
                if description:
                    print("Description  :", description)
            for row in rows:
                print(" ".join(f"[{cell}]" for cell in row))


if __name__ == "__main__":
    main()
