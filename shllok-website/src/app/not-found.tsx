import Link from "next/link";
import Page from "@/components/Page";
export default function P() { return <Page title="The sun set|on this page." lead="It isn't here any more."><Link href="/" className="btn btn-sun">Go home</Link></Page>; }
