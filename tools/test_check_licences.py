import unittest

from check_licences import classify, missing_notice, noticed_libraries, problem_with


class ClassifyTest(unittest.TestCase):
    def test_accepted_licences(self):
        self.assertEqual("Apache-2.0", classify("The Apache Software License, Version 2.0"))
        self.assertEqual("MIT", classify("The MIT License"))
        self.assertEqual("BSD", classify("BSD 3-Clause"))
        self.assertEqual("MPL", classify("Mozilla Public License 2.0"))

    def test_copyleft_licences_are_told_apart(self):
        self.assertEqual("GPL", classify("GNU General Public License v3.0"))
        self.assertEqual("LGPL", classify("GNU Lesser General Public License v2.1"))
        self.assertEqual("AGPL", classify("GNU Affero General Public License v3.0"))
        self.assertEqual("GPL", classify("GPLv2 with Classpath Exception"))

    def test_unrecognised_licence(self):
        self.assertEqual("UNKNOWN", classify("Some Commercial Terms"))


class ProblemTest(unittest.TestCase):
    def test_accepted_library_passes(self):
        self.assertIsNone(problem_with("a:b:1", ["Apache-2.0"]))

    def test_gpl_fails_even_when_dual_licensed(self):
        self.assertIsNotNone(problem_with("a:b:1", ["Apache-2.0", "GPL"]))

    def test_missing_licence_fails(self):
        self.assertIsNotNone(problem_with("a:b:1", []))

    def test_banned_project_fails_whatever_it_declares(self):
        self.assertIsNotNone(
            problem_with("com.github.TeamNewPipe:NewPipeExtractor:1", ["Apache-2.0"])
        )


class NoticeTest(unittest.TestCase):
    noticed = noticed_libraries("== a:kept\nCopyright Someone\n")

    def test_bsd_library_needs_a_notice(self):
        self.assertIsNotNone(missing_notice("a:other:1", ["BSD"], self.noticed))
        self.assertIsNone(missing_notice("a:kept:1", ["BSD"], self.noticed))

    def test_apache_is_covered_by_its_own_text(self):
        self.assertIsNone(missing_notice("a:other:1", ["Apache-2.0"], self.noticed))


if __name__ == "__main__":
    unittest.main()
