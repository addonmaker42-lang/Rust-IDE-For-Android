package com.rustide.android.data

data class ProjectTemplate(val label: String, val files: Map<String, String>)

object Templates {
    val hello = ProjectTemplate(
        label = "Halo Dunia",
        files = mapOf(
            "src/main.rs" to """
                fn main() {
                    println!("Halo dari Rust di Android! 🦀");
                }
            """.trimIndent() + "\n",
        ),
    )

    val traits = ProjectTemplate(
        label = "Struct, Trait & Lifetime",
        files = mapOf(
            "src/main.rs" to """
                use std::fmt;

                trait Bentuk {
                    fn luas(&self) -> f64;
                    fn nama(&self) -> String;
                }

                struct Lingkaran {
                    r: f64,
                }

                struct Persegi {
                    sisi: f64,
                }

                impl Bentuk for Lingkaran {
                    fn luas(&self) -> f64 {
                        std::f64::consts::PI * self.r * self.r
                    }
                    fn nama(&self) -> String {
                        "Lingkaran".to_string()
                    }
                }

                impl Bentuk for Persegi {
                    fn luas(&self) -> f64 {
                        self.sisi * self.sisi
                    }
                    fn nama(&self) -> String {
                        String::from("Persegi")
                    }
                }

                struct Ringkasan<'a>(&'a dyn Bentuk);

                impl<'a> fmt::Display for Ringkasan<'a> {
                    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
                        write!(f, "{} dengan luas {:.2}", self.0.nama(), self.0.luas())
                    }
                }

                fn main() {
                    let daftar: Vec<Box<dyn Bentuk>> = vec![
                        Box::new(Lingkaran { r: 2.0 }),
                        Box::new(Persegi { sisi: 3.0 }),
                    ];
                    for b in daftar.iter() {
                        println!("{}", Ringkasan(&**b));
                    }
                    let total: f64 = daftar.iter().map(|b| b.luas()).sum();
                    println!("Total luas: {:.2}", total);
                }
            """.trimIndent() + "\n",
        ),
    )

    val modules = ProjectTemplate(
        label = "Modul & Unit Test",
        files = mapOf(
            "src/main.rs" to """
                mod matematika;

                fn main() {
                    println!("5! = {}", matematika::faktorial(5));
                    println!("fib(10) = {}", matematika::fibonacci(10));
                }
            """.trimIndent() + "\n",
            "src/matematika.rs" to """
                pub fn faktorial(n: u64) -> u64 {
                    (1..=n).product()
                }

                pub fn fibonacci(n: u32) -> u64 {
                    let (mut a, mut b) = (0u64, 1u64);
                    for _ in 0..n {
                        let t = a + b;
                        a = b;
                        b = t;
                    }
                    a
                }

                #[cfg(test)]
                mod tests {
                    use super::*;

                    #[test]
                    fn faktorial_lima() {
                        assert_eq!(faktorial(5), 120);
                    }

                    #[test]
                    fn fibonacci_sepuluh() {
                        assert_eq!(fibonacci(10), 55);
                    }
                }
            """.trimIndent() + "\n",
        ),
    )

    val all = listOf(hello, traits, modules)
}
